package com.autox.qq.components;

import java.io.IOException;
import java.net.URI;

/**
 * 腾讯 QQ 开放平台客户端接口（面向接口编程）
 * 封装 AccessToken 获取、群消息主动发送及 Webhook Ed25519 签名校验与生成能力
 */
public interface QqOpenApiClient {

    /** 查询机器人专用的安全长连接地址。 */
    URI gatewayUrl(String appId, String token) throws IOException, InterruptedException;

    /**
     * 向腾讯 QQ 开放平台申请机器人短期访问令牌（同时用于连通性测试）
     */
    String fetchAccessToken(String appId, String plainAppSecret);

    /**
     * 向指定 QQ 群 OpenID 发送主动文本消息，返回平台消息 ID
     */
    String sendGroupTextMessage(String appId, String plainAppSecret, String groupOpenid, String messageText);

    /**
     * 为 QQ 开放平台 Webhook 回调地址验证（op=13）生成 Ed25519 十六进制签名
     */
    String signWebhookVerification(String plainAppSecret, String eventTs, String plainToken);

    /**
     * 校验 QQ 开放平台事件回调（op=0）的 Ed25519 签名合法性
     */
    boolean verifyWebhookEventSignature(String plainAppSecret, String signatureHex, String timestampHeader, String rawBody);
}
