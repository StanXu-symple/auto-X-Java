package com.autox.ai.service.impl;

import com.autox.ai.components.AiModelProviderClient;
import com.autox.ai.constant.AiConstants;
import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.entity.AiDataSourceEntity;
import com.autox.ai.mapper.AiDataSourceMapper;
import com.autox.ai.service.AiDataSourceService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.constant.CommonConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.VerificationStatusEnum;
import com.autox.common.exception.BusinessException;
import com.autox.skill.constant.SkillConstants;
import com.autox.skill.dto.SkillRequestsDTO;
import com.autox.skill.enums.ReasoningEffortEnum;
import com.autox.skill.service.AiSkillService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

/**
 * 统一 AI 数据源服务实现类
 */
@Service
public class AiDataSourceServiceImpl implements AiDataSourceService {

    private final AiSkillService skillService;
    private final AiDataSourceMapper dataSourceMapper;
    private final CredentialCipherComponent cipherComponent;
    private final AiModelProviderClient modelProviderClient;

    public AiDataSourceServiceImpl(AiDataSourceMapper dataSourceMapper,
                                   CredentialCipherComponent cipherComponent,
                                   AiModelProviderClient modelProviderClient,
                                   AiSkillService skillService) {
        this.skillService = skillService;
        this.dataSourceMapper = dataSourceMapper;
        this.cipherComponent = cipherComponent;
        this.modelProviderClient = modelProviderClient;
    }

    @Override
    public AiResponsesVO.AiDataSourceStatusVO getDataSourceStatus() {
        AiDataSourceEntity entity = dataSourceMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID);
        return toStatusVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AiDataSourceStatusVO saveDataSource(AiRequestsDTO.AiDataSourceSaveDTO request) {
        AiDataSourceEntity existing = dataSourceMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID);
        String rawApiKey = request.getApiKey() != null ? request.getApiKey().trim() : "";
        String baseUrl = resolveBaseUrl(request.getBaseUrl(), rawApiKey, existing);

        Instant now = Instant.now();
        AiDataSourceEntity entity = new AiDataSourceEntity();
        entity.setId(CommonConstants.SINGLETON_CONFIG_ID);
        entity.setName(request.getName().trim());
        entity.setProtocol(request.getProtocol() != null && !request.getProtocol().isBlank()
                ? request.getProtocol().trim()
                : SkillConstants.PROTOCOL_OPENAI_RESPONSES);
        entity.setBaseUrl(baseUrl);
        entity.setModel(request.getModel().trim());

        if (!rawApiKey.isEmpty()) {
            entity.setEncryptedApiKey(cipherComponent.encrypt(rawApiKey));
            entity.setKeyHint(cipherComponent.maskSecretHint(rawApiKey));
            entity.setKeyFingerprint(cipherComponent.sha256Hex(rawApiKey));
        } else {
            entity.setEncryptedApiKey(existing.getEncryptedApiKey());
            entity.setKeyHint(existing.getKeyHint());
            entity.setKeyFingerprint(existing.getKeyFingerprint());
        }
        entity.setVerificationStatus(VerificationStatusEnum.UNVERIFIED.getCode());
        entity.setVersion(1);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        // 与创作、对话和工作流共用同一份推理设置，在同一个事务中保存。
        if (request.getReasoningEffort() != null) {
            var settings = new SkillRequestsDTO.AiSettingUpdateDTO();
            settings.setReasoningEffort(ReasoningEffortEnum.fromCode(request.getReasoningEffort()).getCode());
            skillService.updateAiSettings(settings);
        }
        dataSourceMapper.upsertDataSource(entity);

        return toStatusVO(dataSourceMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AiResponsesVO.AiDataSourceTestVO testDataSource() {
        AiDataSourceEntity entity = dataSourceMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "尚未配置 AI 数据源，请先保存后再执行测试");
        }
        Instant now = Instant.now();
        try {
            String plainKey = cipherComponent.decrypt(entity.getEncryptedApiKey());
            List<String> models = modelProviderClient.listAvailableModels(entity.getBaseUrl(), plainKey, AiConstants.MODEL_LIST_TIMEOUT_SECONDS);
            entity.setVerificationStatus(VerificationStatusEnum.VALID.getCode());
            entity.setLastVerifiedAt(now);
            entity.setLastError(null);
            entity.setUpdatedAt(now);
            dataSourceMapper.updateById(entity);
            return AiResponsesVO.AiDataSourceTestVO.builder()
                    .valid(true)
                    .verificationStatus(VerificationStatusEnum.VALID.getCode())
                    .message("AI 数据源连接成功，读取到 " + models.size() + " 个模型")
                    .models(models)
                    .checkedAt(now)
                    .build();
        } catch (BusinessException ex) {
            VerificationStatusEnum st = ex.getErrorCode() == ErrorCodeEnum.UNAUTHORIZED
                    ? VerificationStatusEnum.INVALID
                    : VerificationStatusEnum.ERROR;
            entity.setVerificationStatus(st.getCode());
            entity.setLastVerifiedAt(now);
            entity.setLastError(ex.getMessage());
            entity.setUpdatedAt(now);
            dataSourceMapper.updateById(entity);
            return AiResponsesVO.AiDataSourceTestVO.builder()
                    .valid(false)
                    .verificationStatus(st.getCode())
                    .message(ex.getMessage())
                    .models(Collections.emptyList())
                    .checkedAt(now)
                    .build();
        }
    }

    @Override
    public List<String> discoverModels(AiRequestsDTO.ModelDiscoveryDTO request) {
        String key = request.getApiKey() == null ? "" : request.getApiKey().trim();
        AiDataSourceEntity saved = dataSourceMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID);
        String base = resolveBaseUrl(request.getBaseUrl(), key, saved);
        if (key.isEmpty()) key = cipherComponent.decrypt(saved.getEncryptedApiKey());
        try {
            return modelProviderClient.listAvailableModels(base, key, AiConstants.MODEL_LIST_TIMEOUT_SECONDS);
        } catch (BusinessException ex) {
            // 上游凭据被拒不代表管理员登录失效，不能向控制台返回登录态 401。
            if (ex.getErrorCode() == ErrorCodeEnum.UNAUTHORIZED) {
                throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, ex.getMessage());
            }
            throw ex;
        }
    }

    private String resolveBaseUrl(String input, String key, AiDataSourceEntity saved) {
        String base = input.trim().replaceAll(AiConstants.TRAILING_SLASHES, "");
        URI uri;
        try {
            uri = URI.create(base);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "Base URL 格式错误");
        }
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "请填写不含凭据、查询参数或片段的 HTTP(S) 地址");
        }
        // 已有根路径网关保持原样；新填的裸域名默认使用标准版本路径。
        if (uri.getRawPath().isEmpty() && (saved == null || !base.equals(saved.getBaseUrl()))) {
            base += AiConstants.DEFAULT_API_PATH;
        }
        // 必须完整匹配地址（包括路径），禁止把已保存的密钥发送给其他网关。
        if (key.isEmpty() && (saved == null || !base.equals(saved.getBaseUrl()) || saved.getEncryptedApiKey() == null)) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "首次配置或更换 Base URL 时请填写 API Key");
        }
        return base;
    }

    @Override
    public List<String> listRemoteModels() {
        ResolvedAiDataSource ds = requireActiveDataSource();
        return modelProviderClient.listAvailableModels(ds.baseUrl(), ds.plainApiKey(), AiConstants.MODEL_LIST_TIMEOUT_SECONDS);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDataSource() {
        dataSourceMapper.deleteById(CommonConstants.SINGLETON_CONFIG_ID);
    }

    @Override
    public ResolvedAiDataSource requireActiveDataSource() {
        AiDataSourceEntity entity = dataSourceMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID);
        if (entity == null || entity.getEncryptedApiKey() == null) {
            throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "尚未配置统一 AI 数据源，请先前往「数据源 → AI 数据源」完成配置");
        }
        String plainKey = cipherComponent.decrypt(entity.getEncryptedApiKey());
        return new ResolvedAiDataSource(
                entity.getName(),
                entity.getProtocol(),
                entity.getBaseUrl(),
                entity.getModel(),
                plainKey,
                entity.getVersion() == null ? 1 : entity.getVersion()
        );
    }

    private AiResponsesVO.AiDataSourceStatusVO toStatusVO(AiDataSourceEntity e) {
        String effort = skillService.getAiSettingEntity().getReasoningEffort();
        if (e == null) {
            return AiResponsesVO.AiDataSourceStatusVO.builder()
                    .configured(false)
                    .reasoningEffort(effort)
                    .protocol(SkillConstants.PROTOCOL_OPENAI_RESPONSES)
                    .verificationStatus(VerificationStatusEnum.UNVERIFIED.getCode())
                    .version(0)
                    .cacheActive(false)
                    .cacheTtlSeconds(CommonConstants.DEFAULT_CREDENTIAL_CACHE_TTL_SECONDS)
                    .build();
        }
        return AiResponsesVO.AiDataSourceStatusVO.builder()
                .configured(true)
                .reasoningEffort(effort)
                .name(e.getName())
                .protocol(e.getProtocol())
                .baseUrl(e.getBaseUrl())
                .model(e.getModel())
                .keyHint(e.getKeyHint())
                .verificationStatus(e.getVerificationStatus())
                .lastVerifiedAt(e.getLastVerifiedAt())
                .lastError(e.getLastError())
                .version(e.getVersion())
                .cacheActive(true)
                .cacheTtlSeconds(CommonConstants.DEFAULT_CREDENTIAL_CACHE_TTL_SECONDS)
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}
