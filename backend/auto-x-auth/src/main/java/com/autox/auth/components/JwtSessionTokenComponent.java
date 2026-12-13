package com.autox.auth.components;

import com.autox.common.config.AutoXSecurityProperties;
import com.autox.common.constant.AuthConstants;
import com.autox.common.dto.AdminPrincipal;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Date;

/**
 * 管理员认证 JWT 签发与验签组件
 * 携带管理员主键 sub、用户名、角色、会话 ID（sid）与令牌唯一号（jti）
 */
@Component
public class JwtSessionTokenComponent {

    private final AutoXSecurityProperties securityProperties;

    public JwtSessionTokenComponent(AutoXSecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    /**
     * 签发带会话绑定的 JWT 访问令牌
     */
    public String generateToken(Integer adminId,
                                String username,
                                String sessionId,
                                String jti,
                                Instant issuedAt,
                                Instant expiresAt) {
        SecretKey key = buildSigningKey();
        return Jwts.builder()
                .subject(String.valueOf(adminId))
                .id(jti)
                .claim(AuthConstants.CLAIM_SESSION_ID, sessionId)
                .claim(AuthConstants.CLAIM_USERNAME, username)
                .claim(AuthConstants.CLAIM_ROLE, AuthConstants.DEFAULT_ADMIN_ROLE)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
    }

    /**
     * 解析并验签 JWT 令牌，提取管理员身份快照
     */
    public AdminPrincipal parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(buildSigningKey())
                    .build()
                    .parseSignedClaims(token.trim())
                    .getPayload();

            Integer adminId = Integer.valueOf(claims.getSubject());
            String sessionId = claims.get(AuthConstants.CLAIM_SESSION_ID, String.class);
            String username = claims.get(AuthConstants.CLAIM_USERNAME, String.class);
            String jti = claims.getId();

            if (sessionId == null || jti == null || username == null) {
                throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
            }
            return AdminPrincipal.builder()
                    .id(adminId)
                    .username(username)
                    .sessionId(sessionId)
                    .tokenJti(jti)
                    .build();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED);
        }
    }

    private SecretKey buildSigningKey() {
        try {
            String rawSecret = securityProperties.getJwtSecretKey();
            if (rawSecret == null || rawSecret.trim().length() < 16) {
                throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "JWT 签名密钥配置长度不足");
            }
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha256.digest(rawSecret.trim().getBytes(StandardCharsets.UTF_8));
            return Keys.hmacShaKeyFor(keyBytes);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "初始化 JWT 签名密钥失败");
        }
    }
}
