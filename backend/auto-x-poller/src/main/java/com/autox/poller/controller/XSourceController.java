package com.autox.poller.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import com.autox.poller.dto.TwscrapeCredentialSaveDTO;
import com.autox.poller.dto.XBearerTokenSaveDTO;
import com.autox.poller.dto.XSourceProviderSwitchDTO;
import com.autox.poller.service.XSourceCredentialService;
import com.autox.poller.vo.XSourceStatusVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * Auto-X 外部 X 数据源与加密凭据配置控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX)
public class XSourceController {

    private final XSourceCredentialService credentialService;

    public XSourceController(XSourceCredentialService credentialService) {
        this.credentialService = credentialService;
    }

    @GetMapping("/x-sources/status")
    public XSourceStatusVO querySourceStatus() {
        return credentialService.getSourceStatus();
    }

    @PutMapping("/x-sources/provider")
    public XSourceStatusVO switchActiveProvider(@Valid @RequestBody XSourceProviderSwitchDTO body) {
        return credentialService.switchProvider(body);
    }

    @PutMapping("/x-credentials/bearer-token")
    public XSourceStatusVO.XCredentialStatusVO saveOfficialBearer(@Valid @RequestBody XBearerTokenSaveDTO body) {
        return credentialService.saveBearerToken(body);
    }

    @PostMapping("/x-credentials/test")
    public XSourceStatusVO.CredentialTestResultVO verifyOfficialBearer() {
        return credentialService.testBearerToken();
    }

    @DeleteMapping("/x-credentials/bearer-token")
    public MessageVO removeOfficialBearer() {
        credentialService.deleteBearerToken();
        return MessageVO.of("官方 X API 凭据已移除");
    }

    @PutMapping("/x-sources/twscrape/credentials")
    public XSourceStatusVO saveTwscrapeCookie(@Valid @RequestBody TwscrapeCredentialSaveDTO body) {
        return credentialService.saveTwscrapeCredentials(body);
    }

    @PostMapping("/x-sources/twscrape/test")
    public XSourceStatusVO.CredentialTestResultVO verifyTwscrapeCookie() {
        return credentialService.testTwscrapeCredentials();
    }

    @DeleteMapping("/x-sources/twscrape/credentials")
    public MessageVO removeTwscrapeCookie() {
        credentialService.deleteTwscrapeCredentials();
        return MessageVO.of("twscrape 凭据已移除");
    }
}
