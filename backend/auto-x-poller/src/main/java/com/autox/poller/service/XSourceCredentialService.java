package com.autox.poller.service;

import com.autox.poller.components.XDataSourceClient;
import com.autox.poller.dto.TwscrapeCredentialSaveDTO;
import com.autox.poller.dto.XBearerTokenSaveDTO;
import com.autox.poller.dto.XSourceProviderSwitchDTO;
import com.autox.poller.enums.XProviderTypeEnum;
import com.autox.poller.vo.XSourceStatusVO;

/**
 * X 数据源与加密凭据服务接口（面向接口编程）
 */
public interface XSourceCredentialService {

    /**
     * 获取官方 API 与 twscrape 双通道凭据状态及当前激活数据源
     */
    XSourceStatusVO getSourceStatus();

    /**
     * 切换当前生效的 X 数据源
     */
    XSourceStatusVO switchProvider(XSourceProviderSwitchDTO request);

    /**
     * 保存官方 X API Bearer Token
     */
    XSourceStatusVO.XCredentialStatusVO saveBearerToken(XBearerTokenSaveDTO request);

    /**
     * 测试官方 X API Bearer Token 连通性
     */
    XSourceStatusVO.CredentialTestResultVO testBearerToken();

    /**
     * 删除官方 X API Bearer Token
     */
    void deleteBearerToken();

    /**
     * 保存实验性 twscrape Cookie 凭据
     */
    XSourceStatusVO saveTwscrapeCredentials(TwscrapeCredentialSaveDTO request);

    /**
     * 测试 twscrape Cookie 凭据连通性
     */
    XSourceStatusVO.CredentialTestResultVO testTwscrapeCredentials();

    /**
     * 删除 twscrape Cookie 凭据
     */
    void deleteTwscrapeCredentials();

    /**
     * 为轮询器获取当前激活数据源客户端及已解密凭据
     */
    ActiveXClientContext resolveActiveClientContext();

    record ActiveXClientContext(XProviderTypeEnum provider, XDataSourceClient client, String decryptedCredential) {
    }
}
