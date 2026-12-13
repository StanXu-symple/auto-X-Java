package com.autox.auth.service.impl;

import com.autox.auth.components.JwtSessionTokenComponent;
import com.autox.auth.components.PasswordHasher;
import com.autox.auth.dto.ChangePasswordRequestDTO;
import com.autox.auth.dto.LoginRequestDTO;
import com.autox.auth.entity.AdminEntity;
import com.autox.auth.entity.ServiceAuthAuditEntity;
import com.autox.auth.entity.ServiceAuthRevocationEntity;
import com.autox.auth.entity.ServiceAuthSessionEntity;
import com.autox.auth.mapper.AdminMapper;
import com.autox.auth.mapper.ServiceAuthAuditMapper;
import com.autox.auth.mapper.ServiceAuthRevocationMapper;
import com.autox.auth.mapper.ServiceAuthSessionMapper;
import com.autox.auth.service.AuthService;
import com.autox.auth.vo.AuthUserVO;
import com.autox.auth.vo.LoginResponseVO;
import com.autox.common.components.JsonComponent;
import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.constant.AuthConstants;
import com.autox.common.dto.AdminPrincipal;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 管理员认证与会话管理服务实现类
 * 核心安全逻辑：
 * 1. 登录采用 Argon2id 校验密码哈希，成功后在 PostgreSQL 创建带 sid/jti 的权威会话并记录审计日志；
 * 2. 每次请求鉴权除验证 JWT 签名与过期时间外，同步校验数据库中会话未吊销、令牌未在黑名单且管理员处于启用态；
 * 3. 修改密码强制校验最小 12 位长度且与旧密码不同，更新后立即吊销该管理员的所有活跃会话，强制重新登录。
 */
@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private final AdminMapper adminMapper;
    private final ServiceAuthSessionMapper sessionMapper;
    private final ServiceAuthRevocationMapper revocationMapper;
    private final ServiceAuthAuditMapper auditMapper;
    private final PasswordHasher passwordHasher;
    private final JwtSessionTokenComponent jwtTokenComponent;
    private final AutoXSecurityProperties securityProperties;
    private final JsonComponent jsonComponent;

    public AuthServiceImpl(AdminMapper adminMapper,
                           ServiceAuthSessionMapper sessionMapper,
                           ServiceAuthRevocationMapper revocationMapper,
                           ServiceAuthAuditMapper auditMapper,
                           PasswordHasher passwordHasher,
                           JwtSessionTokenComponent jwtTokenComponent,
                           AutoXSecurityProperties securityProperties,
                           JsonComponent jsonComponent) {
        this.adminMapper = adminMapper;
        this.sessionMapper = sessionMapper;
        this.revocationMapper = revocationMapper;
        this.auditMapper = auditMapper;
        this.passwordHasher = passwordHasher;
        this.jwtTokenComponent = jwtTokenComponent;
        this.securityProperties = securityProperties;
        this.jsonComponent = jsonComponent;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ensureDefaultAdminSeeded() {
        String username = securityProperties.getAdminUsername().trim();
        AdminEntity existing = adminMapper.selectByUsername(username);
        if (existing != null) {
            return;
        }
        Instant now = Instant.now();
        AdminEntity admin = new AdminEntity();
        admin.setUsername(username);
        admin.setPasswordHash(passwordHasher.hash(securityProperties.getAdminPassword()));
        admin.setIsActive(Boolean.TRUE);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        adminMapper.insert(admin);
        log.info("已完成初始管理员账号幂等初始化: username={}", username);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LoginResponseVO login(LoginRequestDTO request, String remoteAddress) {
        String username = request.getUsername().trim();
        AdminEntity admin = adminMapper.selectByUsername(username);
        Instant now = Instant.now();

        if (admin == null || !Boolean.TRUE.equals(admin.getIsActive())
                || !passwordHasher.matches(request.getPassword(), admin.getPasswordHash())) {
            writeAudit(AuthConstants.EVENT_LOGIN_FAILED, username, null, null, false, remoteAddress,
                    Map.of("username", username));
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "用户名或密码错误");
        }

        String sid = UUID.randomUUID().toString();
        String jti = UUID.randomUUID().toString();
        long ttlSeconds = Math.max(securityProperties.getSessionTtlSeconds(), 300L);
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        ServiceAuthSessionEntity session = new ServiceAuthSessionEntity();
        session.setSid(sid);
        session.setAdminId(admin.getId());
        session.setJti(jti);
        session.setExpiresAt(expiresAt);
        session.setCreatedAt(now);
        session.setLastSeenAt(now);
        sessionMapper.insert(session);

        admin.setLastLoginAt(now);
        admin.setUpdatedAt(now);
        adminMapper.updateById(admin);

        String accessToken = jwtTokenComponent.generateToken(
                admin.getId(), admin.getUsername(), sid, jti, now, expiresAt
        );
        writeAudit(AuthConstants.EVENT_LOGIN_SUCCESS, String.valueOf(admin.getId()), sid, jti, true, remoteAddress,
                Map.of("username", admin.getUsername()));

        return LoginResponseVO.builder()
                .accessToken(accessToken)
                .tokenType(AuthConstants.TOKEN_TYPE_BEARER)
                .expiresIn(ttlSeconds)
                .user(toAuthUserVO(admin))
                .build();
    }

    @Override
    public AuthUserVO getCurrentUser(AdminPrincipal principal) {
        AdminEntity admin = adminMapper.selectById(principal.getId());
        if (admin == null || !Boolean.TRUE.equals(admin.getIsActive())) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }
        return toAuthUserVO(admin);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(AdminPrincipal principal, ChangePasswordRequestDTO request, String remoteAddress) {
        if (request.getNewPassword().length() < AuthConstants.MIN_PASSWORD_LENGTH) {
            throw new BusinessException(
                    ErrorCodeEnum.UNPROCESSABLE_ENTITY,
                    "新密码长度不能少于 " + AuthConstants.MIN_PASSWORD_LENGTH + " 位"
            );
        }
        AdminEntity admin = adminMapper.selectById(principal.getId());
        if (admin == null || !Boolean.TRUE.equals(admin.getIsActive())) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }
        if (!passwordHasher.matches(request.getCurrentPassword(), admin.getPasswordHash())) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "当前密码校验未通过");
        }
        if (passwordHasher.matches(request.getNewPassword(), admin.getPasswordHash())) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "新密码不能与当前密码相同");
        }

        Instant now = Instant.now();
        admin.setPasswordHash(passwordHasher.hash(request.getNewPassword()));
        admin.setUpdatedAt(now);
        adminMapper.updateById(admin);

        // 查询并批量吊销该管理员的所有活跃会话，确保所有终端旧令牌立即失效
        List<ServiceAuthSessionEntity> activeSessions = sessionMapper.selectActiveByAdminId(admin.getId(), now);
        for (ServiceAuthSessionEntity active : activeSessions) {
            ServiceAuthRevocationEntity rev = new ServiceAuthRevocationEntity();
            rev.setJti(active.getJti());
            rev.setSid(active.getSid());
            rev.setExpiresAt(active.getExpiresAt());
            rev.setRevokedAt(now);
            rev.setReason(AuthConstants.REVOKE_REASON_PASSWORD_CHANGE);
            revocationMapper.insertIgnoreConflict(rev);
        }
        sessionMapper.revokeAllByAdminId(admin.getId(), now, AuthConstants.REVOKE_REASON_PASSWORD_CHANGE);

        writeAudit(AuthConstants.EVENT_PASSWORD_CHANGED, String.valueOf(admin.getId()),
                principal.getSessionId(), principal.getTokenJti(), true, remoteAddress,
                Map.of("revoked_sessions", activeSessions.size()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void logout(AdminPrincipal principal, String remoteAddress) {
        Instant now = Instant.now();
        ServiceAuthSessionEntity session = sessionMapper.selectById(principal.getSessionId());
        if (session != null && session.getRevokedAt() == null) {
            session.setRevokedAt(now);
            session.setRevokeReason(AuthConstants.REVOKE_REASON_LOGOUT);
            sessionMapper.updateById(session);

            ServiceAuthRevocationEntity rev = new ServiceAuthRevocationEntity();
            rev.setJti(session.getJti());
            rev.setSid(session.getSid());
            rev.setExpiresAt(session.getExpiresAt());
            rev.setRevokedAt(now);
            rev.setReason(AuthConstants.REVOKE_REASON_LOGOUT);
            revocationMapper.insertIgnoreConflict(rev);
        }
        writeAudit(AuthConstants.EVENT_LOGOUT, String.valueOf(principal.getId()),
                principal.getSessionId(), principal.getTokenJti(), true, remoteAddress, null);
    }

    @Override
    public AdminPrincipal verifyBearerTokenAndSession(String bearerToken) {
        AdminPrincipal principal = jwtTokenComponent.parseAndValidate(bearerToken);
        Instant now = Instant.now();

        if (revocationMapper.existsByJti(principal.getTokenJti())) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }

        ServiceAuthSessionEntity session = sessionMapper.selectById(principal.getSessionId());
        if (session == null
                || session.getRevokedAt() != null
                || session.getExpiresAt() == null
                || !session.getExpiresAt().isAfter(now)
                || !principal.getId().equals(session.getAdminId())) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }

        AdminEntity admin = adminMapper.selectById(principal.getId());
        if (admin == null || !Boolean.TRUE.equals(admin.getIsActive())) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }
        principal.setUsername(admin.getUsername());
        return principal;
    }

    private AuthUserVO toAuthUserVO(AdminEntity admin) {
        return AuthUserVO.builder()
                .id(admin.getId())
                .username(admin.getUsername())
                .displayName(admin.getUsername())
                .role(AuthConstants.DEFAULT_ADMIN_ROLE)
                .isActive(admin.getIsActive())
                .build();
    }

    private void writeAudit(String eventType,
                            String actorId,
                            String sid,
                            String jti,
                            boolean success,
                            String remoteAddress,
                            Map<String, Object> details) {
        ServiceAuthAuditEntity audit = new ServiceAuthAuditEntity();
        audit.setEventType(eventType);
        audit.setActorType(AuthConstants.ACTOR_TYPE_ADMIN);
        audit.setActorId(actorId);
        audit.setSubject(actorId);
        audit.setSid(sid);
        audit.setJti(jti);
        audit.setSuccess(success);
        audit.setRemoteAddress(remoteAddress);
        audit.setDetails(details != null ? jsonComponent.toJson(details) : null);
        audit.setCreatedAt(Instant.now());
        auditMapper.insertAuditRecord(audit);
    }
}
