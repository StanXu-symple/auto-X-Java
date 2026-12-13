package com.autox.qq.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.constant.HeaderConstants;
import com.autox.qq.service.QqChannelService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 腾讯 QQ 开放平台公网事件回调控制器（挂载路径：/qq/webhook）
 */
@RestController
public class QqWebhookController {

    private final QqChannelService qqChannelService;

    public QqWebhookController(QqChannelService qqChannelService) {
        this.qqChannelService = qqChannelService;
    }

    @PostMapping({ApiPathConstants.QQ_WEBHOOK_PATH, ApiPathConstants.QQ_WEBHOOK_PATH + "/"})
    public Map<String, Object> receiveQqEvent(@RequestBody String rawPayload,
                                              HttpServletRequest servletRequest) {
        String signature = servletRequest.getHeader(HeaderConstants.QQ_SIGNATURE_ED25519);
        String timestamp = servletRequest.getHeader(HeaderConstants.QQ_SIGNATURE_TIMESTAMP);
        return qqChannelService.handleTencentWebhook(signature, timestamp, rawPayload);
    }
}
