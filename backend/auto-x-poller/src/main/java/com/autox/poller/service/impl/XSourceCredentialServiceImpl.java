package com.autox.poller.service.impl;

import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.constant.CommonConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.VerificationStatusEnum;
import com.autox.common.exception.BusinessException;
import com.autox.poller.components.XDataSourceClient;
import com.autox.poller.constant.PollingConstants;
import com.autox.poller.dto.TwscrapeCredentialSaveDTO;
import com.autox.poller.dto.XBearerTokenSaveDTO;
import com.autox.poller.dto.XSourceProviderSwitchDTO;
import com.autox.poller.entity.XCredentialEntity;
import com.autox.poller.enums.XProviderTypeEnum;
import com.autox.poller.mapper.XCredentialMapper;
import com.autox.poller.service.AppSettingService;
import com.autox.poller.service.XSourceCredentialService;
import com.autox.poller.vo.XSourceStatusVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * X 数据源与加密凭据服务实现类
 * 凭据全部采用 AES-256-GCM 加密写入 PostgreSQL，API 响应仅返回脱敏尾号提示
 */
@Service
public class XSourceCredentialServiceImpl implements XSourceCredentialService {

    private final XCredentialMapper xCredentialMapper;
    private final AppSettingService appSettingService;
    private final CredentialCipherComponent cipherComponent;
    private final JsonComponent jsonComponent;
    private final Map<XProviderTypeEnum, XDataSourceClient> clientRegistry;

    public XSourceCredentialServiceImpl(XCredentialMapper xCredentialMapper,
                                        AppSettingService appSettingService,
                                        CredentialCipherComponent cipherComponent,
                                        JsonComponent jsonComponent,
                                        List<XDataSourceClient> clients) {
        this.xCredentialMapper = xCredentialMapper;
        this.appSettingService = appSettingService;
        this.cipherComponent = cipherComponent;
        this.jsonComponent = jsonComponent;
        this.clientRegistry = new EnumMap<>(XProviderTypeEnum.class);
        for (XDataSourceClient client : clients) {
            this.clientRegistry.put(client.supportedProvider(), client);
        }
    }

    @Override
    public XSourceStatusVO getSourceStatus() {
        XProviderTypeEnum activeProvider = appSettingService.getActiveXProvider();
        XCredentialEntity official = xCredentialMapper.selectById(CommonConstants.X_OFFICIAL_CREDENTIAL_ID);
        XCredentialEntity twscrape = xCredentialMapper.selectById(CommonConstants.X_TWSCRAPE_CREDENTIAL_ID);

        Instant latestUpdated = official != null ? official.getUpdatedAt() : null;
        if (twscrape != null && twscrape.getUpdatedAt() != null) {
            if (latestUpdated == null || twscrape.getUpdatedAt().isAfter(latestUpdated)) {
                latestUpdated = twscrape.getUpdatedAt();
            }
        }
        return XSourceStatusVO.builder()
                .activeProvider(activeProvider.getCode())
                .officialApi(toOfficialVO(official))
                .twscrape(toTwscrapeVO(twscrape))
                .updatedAt(latestUpdated)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public XSourceStatusVO switchProvider(XSourceProviderSwitchDTO request) {
        XProviderTypeEnum targetProvider;
        try {
            targetProvider = XProviderTypeEnum.fromCode(request.getProvider());
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, ex.getMessage());
        }
        appSettingService.switchActiveXProvider(targetProvider);
        return getSourceStatus();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public XSourceStatusVO.XCredentialStatusVO saveBearerToken(XBearerTokenSaveDTO request) {
        String rawToken = request.getBearerToken().trim();
        String method = request.getAcquisitionMethod() != null && !request.getAcquisitionMethod().isBlank()
                ? request.getAcquisitionMethod().trim()
                : "developer_console";

        Instant now = Instant.now();
        XCredentialEntity entity = new XCredentialEntity();
        entity.setId(CommonConstants.X_OFFICIAL_CREDENTIAL_ID);
        entity.setCredentialType(PollingConstants.CREDENTIAL_TYPE_BEARER);
        entity.setEncryptedValue(cipherComponent.encrypt(rawToken));
        entity.setTokenHint(cipherComponent.maskSecretHint(rawToken));
        entity.setTokenFingerprint(cipherComponent.sha256Hex(rawToken));
        entity.setAcquisitionMethod(method);
        entity.setVerificationStatus(VerificationStatusEnum.UNVERIFIED.getCode());
        entity.setVersion(1);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        xCredentialMapper.upsertCredential(entity);

        return toOfficialVO(xCredentialMapper.selectById(CommonConstants.X_OFFICIAL_CREDENTIAL_ID));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public XSourceStatusVO.CredentialTestResultVO testBearerToken() {
        return verifyStoredCredential(CommonConstants.X_OFFICIAL_CREDENTIAL_ID, XProviderTypeEnum.OFFICIAL_API);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBearerToken() {
        xCredentialMapper.deleteById(CommonConstants.X_OFFICIAL_CREDENTIAL_ID);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public XSourceStatusVO saveTwscrapeCredentials(TwscrapeCredentialSaveDTO request) {
        if (!Boolean.TRUE.equals(request.getAcknowledgedRisk())) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "启用 twscrape 实验模式前需确认已知晓账号风控风险");
        }
        String label = request.getAccountLabel().trim().replaceFirst("^@", "");
        String payloadJson = jsonComponent.toJson(Map.of(
                "account_label", label,
                "auth_token", request.getAuthToken().trim(),
                "ct0", request.getCt0().trim()
        ));
        Instant now = Instant.now();
        XCredentialEntity entity = new XCredentialEntity();
        entity.setId(CommonConstants.X_TWSCRAPE_CREDENTIAL_ID);
        entity.setCredentialType(PollingConstants.CREDENTIAL_TYPE_TWSCRAPE);
        entity.setEncryptedValue(cipherComponent.encrypt(payloadJson));
        entity.setTokenHint("@" + (label.length() > 14 ? label.substring(0, 14) : label));
        entity.setTokenFingerprint(cipherComponent.sha256Hex(payloadJson));
        entity.setAcquisitionMethod(PollingConstants.ACQUISITION_BROWSER_COOKIE);
        entity.setVerificationStatus(VerificationStatusEnum.UNVERIFIED.getCode());
        entity.setVersion(1);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        xCredentialMapper.upsertCredential(entity);
        return getSourceStatus();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public XSourceStatusVO.CredentialTestResultVO testTwscrapeCredentials() {
        return verifyStoredCredential(CommonConstants.X_TWSCRAPE_CREDENTIAL_ID, XProviderTypeEnum.TWSCRAPE);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTwscrapeCredentials() {
        xCredentialMapper.deleteById(CommonConstants.X_TWSCRAPE_CREDENTIAL_ID);
    }

    @Override
    public ActiveXClientContext resolveActiveClientContext() {
        XProviderTypeEnum provider = appSettingService.getActiveXProvider();
        int credId = provider == XProviderTypeEnum.OFFICIAL_API
                ? CommonConstants.X_OFFICIAL_CREDENTIAL_ID
                : CommonConstants.X_TWSCRAPE_CREDENTIAL_ID;
        XCredentialEntity entity = xCredentialMapper.selectById(credId);
        if (entity == null || entity.getEncryptedValue() == null) {
            throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE,
                    "当前激活的 X 数据源（" + provider.getDescription() + "）尚未配置访问凭据");
        }
        XDataSourceClient client = clientRegistry.get(provider);
        String decrypted = cipherComponent.decrypt(entity.getEncryptedValue());
        return new ActiveXClientContext(provider, client, decrypted);
    }

    private XSourceStatusVO.CredentialTestResultVO verifyStoredCredential(int credentialId, XProviderTypeEnum provider) {
        XCredentialEntity entity = xCredentialMapper.selectById(credentialId);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "尚未保存对应数据源凭据，请先保存后再执行连通测试");
        }
        Instant now = Instant.now();
        XDataSourceClient client = clientRegistry.get(provider);
        try {
            String decrypted = cipherComponent.decrypt(entity.getEncryptedValue());
            String msg = client.verifyCredential(decrypted);
            entity.setVerificationStatus(VerificationStatusEnum.VALID.getCode());
            entity.setLastVerifiedAt(now);
            entity.setLastError(null);
            entity.setUpdatedAt(now);
            xCredentialMapper.updateById(entity);
            return XSourceStatusVO.CredentialTestResultVO.builder()
                    .valid(true)
                    .verificationStatus(VerificationStatusEnum.VALID.getCode())
                    .message(msg)
                    .checkedAt(now)
                    .build();
        } catch (BusinessException ex) {
            VerificationStatusEnum status = ex.getErrorCode() == ErrorCodeEnum.UNAUTHORIZED
                    ? VerificationStatusEnum.INVALID
                    : VerificationStatusEnum.ERROR;
            entity.setVerificationStatus(status.getCode());
            entity.setLastVerifiedAt(now);
            entity.setLastError(ex.getMessage());
            entity.setUpdatedAt(now);
            xCredentialMapper.updateById(entity);
            return XSourceStatusVO.CredentialTestResultVO.builder()
                    .valid(false)
                    .verificationStatus(status.getCode())
                    .message(ex.getMessage())
                    .checkedAt(now)
                    .build();
        }
    }

    private XSourceStatusVO.XCredentialStatusVO toOfficialVO(XCredentialEntity entity) {
        if (entity == null) {
            return XSourceStatusVO.XCredentialStatusVO.builder()
                    .configured(false)
                    .verificationStatus(VerificationStatusEnum.UNVERIFIED.getCode())
                    .version(0)
                    .cacheActive(false)
                    .cacheTtlSeconds(CommonConstants.DEFAULT_CREDENTIAL_CACHE_TTL_SECONDS)
                    .build();
        }
        return XSourceStatusVO.XCredentialStatusVO.builder()
                .configured(true)
                .tokenHint(entity.getTokenHint())
                .acquisitionMethod(entity.getAcquisitionMethod())
                .verificationStatus(entity.getVerificationStatus())
                .lastVerifiedAt(entity.getLastVerifiedAt())
                .lastError(entity.getLastError())
                .updatedAt(entity.getUpdatedAt())
                .version(entity.getVersion())
                .cacheActive(true)
                .cacheTtlSeconds(CommonConstants.DEFAULT_CREDENTIAL_CACHE_TTL_SECONDS)
                .build();
    }

    private XSourceStatusVO.TwscrapeCredentialStatusVO toTwscrapeVO(XCredentialEntity entity) {
        if (entity == null) {
            return XSourceStatusVO.TwscrapeCredentialStatusVO.builder()
                    .configured(false)
                    .verificationStatus(VerificationStatusEnum.UNVERIFIED.getCode())
                    .version(0)
                    .cacheActive(false)
                    .cacheTtlSeconds(CommonConstants.DEFAULT_CREDENTIAL_CACHE_TTL_SECONDS)
                    .build();
        }
        return XSourceStatusVO.TwscrapeCredentialStatusVO.builder()
                .configured(true)
                .accountHint(entity.getTokenHint())
                .verificationStatus(entity.getVerificationStatus())
                .lastVerifiedAt(entity.getLastVerifiedAt())
                .lastError(entity.getLastError())
                .updatedAt(entity.getUpdatedAt())
                .version(entity.getVersion())
                .cacheActive(true)
                .cacheTtlSeconds(CommonConstants.DEFAULT_CREDENTIAL_CACHE_TTL_SECONDS)
                .build();
    }
}
