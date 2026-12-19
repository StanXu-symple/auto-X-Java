package com.autox.qq.components;

import com.autox.common.components.JsonComponent;
import com.autox.common.constant.HeaderConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.qq.constant.QqConstants;
import com.autox.qq.constant.QqGatewayConstants;
import com.fasterxml.jackson.databind.JsonNode;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 腾讯 QQ 开放平台官方 HTTP 与 Ed25519 验签客户端实现类
 *
 * 核心协议细节：
 * 1. AccessToken 缓存：通过 https://bots.qq.com/app/getAppAccessToken 获取短期凭证，按 expires_in 提前 60 秒自动刷新；
 * 2. Ed25519 种子派生规则：遵循腾讯 QQ 开放平台规范，将 AppSecret 循环拼接至恰好 32 字节作为 Ed25519 私钥种子；
 * 3. op=13 验证响应：对 (event_ts + plain_token) 执行 Ed25519 签名并返回小写十六进制字符串；
 * 4. op=0 事件验签：对 (X-Signature-Timestamp + rawBody) 使用派生公钥校验 X-Signature-Ed25519 头。
 */
@Component
public class TencentQqOpenApiClientImpl implements QqOpenApiClient {

    private final JsonComponent jsonComponent;
    private final HttpClient httpClient;
    private final Map<String, CachedToken> tokenCache = new ConcurrentHashMap<>();

    private record CachedToken(String token, Instant expiresAt) {
    }

    public TencentQqOpenApiClientImpl(JsonComponent jsonComponent) {
        this.jsonComponent = jsonComponent;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Override
    public URI gatewayUrl(String appId, String token) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(QqGatewayConstants.URL))
                .header(HeaderConstants.AUTHORIZATION, QqConstants.QQ_BOT_AUTH_PREFIX + token)
                .header(QqGatewayConstants.APP_HEADER, appId)
                .timeout(QqGatewayConstants.TIMEOUT).GET().build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("网关查询失败，HTTP " + response.statusCode());
        }
        JsonNode data = jsonComponent.fromJson(response.body(), JsonNode.class);
        if (data.path("shards").asInt(1) != 1) throw new IOException("暂不支持多分片网关");
        URI url = URI.create(data.path("url").asText(""));
        if (!"wss".equalsIgnoreCase(url.getScheme()) || url.getHost() == null) {
            throw new IOException("平台未返回安全网关地址");
        }
        return url;
    }

    @Override
    public String fetchAccessToken(String appId, String plainAppSecret) {
        String cacheKey = appId + ":" + plainAppSecret.hashCode();
        CachedToken cached = tokenCache.get(cacheKey);
        Instant now = Instant.now();
        if (cached != null && cached.expiresAt().isAfter(now.plusSeconds(60))) {
            return cached.token();
        }

        try {
            String body = jsonComponent.toJson(Map.of(
                    "appId", appId.trim(),
                    "clientSecret", plainAppSecret.trim()
            ));
            HttpRequest request = HttpRequest.newBuilder(URI.create(QqConstants.QQ_ACCESS_TOKEN_URL))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED,
                        "获取 QQ 机器人凭证失败（HTTP " + response.statusCode() + "）");
            }
            JsonNode node = jsonComponent.fromJson(response.body(), JsonNode.class);
            if (node == null || !node.hasNonNull("access_token")) {
                String msg = node != null && node.hasNonNull("message") ? node.get("message").asText() : "AppID 或 AppSecret 无效";
                throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, msg);
            }
            String accessToken = node.get("access_token").asText();
            long expiresIn = node.path("expires_in").asLong(7200L);
            tokenCache.put(cacheKey, new CachedToken(accessToken, now.plusSeconds(Math.max(120L, expiresIn))));
            return accessToken;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "请求腾讯 QQ 认证服务网络异常: " + ex.getMessage());
        }
    }

    @Override
    public String sendGroupTextMessage(String appId, String plainAppSecret, String groupOpenid, String messageText) {
        String accessToken = fetchAccessToken(appId, plainAppSecret);
        String url = String.format(QqConstants.QQ_GROUP_MESSAGE_URL_TEMPLATE, groupOpenid.trim());
        try {
            String payload = jsonComponent.toJson(Map.of(
                    "content", messageText,
                    "msg_type", 0
            ));
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .header(HeaderConstants.AUTHORIZATION, QqConstants.QQ_BOT_AUTH_PREFIX + accessToken)
                    .header(QqGatewayConstants.APP_HEADER, appId.trim())
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(25))
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode node = jsonComponent.fromJson(response.body(), JsonNode.class);
                return node != null && node.hasNonNull("id") ? node.get("id").asText() : "ok";
            }
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR,
                    "QQ 群消息发送失败（HTTP " + response.statusCode() + "）: " + response.body());
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "发送 QQ 群消息网络异常: " + ex.getMessage());
        }
    }

    @Override
    public String signWebhookVerification(String plainAppSecret, String eventTs, String plainToken) {
        byte[] seed = build32ByteSeed(plainAppSecret);
        Ed25519PrivateKeyParameters privateKey = new Ed25519PrivateKeyParameters(seed, 0);
        byte[] message = (eventTs + plainToken).getBytes(StandardCharsets.UTF_8);

        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, privateKey);
        signer.update(message, 0, message.length);
        byte[] signature = signer.generateSignature();
        return HexFormat.of().formatHex(signature);
    }

    @Override
    public boolean verifyWebhookEventSignature(String plainAppSecret,
                                               String signatureHex,
                                               String timestampHeader,
                                               String rawBody) {
        if (signatureHex == null || timestampHeader == null || rawBody == null) {
            return false;
        }
        try {
            byte[] seed = build32ByteSeed(plainAppSecret);
            Ed25519PrivateKeyParameters privateKey = new Ed25519PrivateKeyParameters(seed, 0);
            Ed25519PublicKeyParameters publicKey = privateKey.generatePublicKey();

            byte[] sigBytes = HexFormat.of().parseHex(signatureHex.trim());
            byte[] message = (timestampHeader + rawBody).getBytes(StandardCharsets.UTF_8);

            Ed25519Signer verifier = new Ed25519Signer();
            verifier.init(false, publicKey);
            verifier.update(message, 0, message.length);
            return verifier.verifySignature(sigBytes);
        } catch (Exception ex) {
            return false;
        }
    }

    private byte[] build32ByteSeed(String secret) {
        byte[] raw = secret.trim().getBytes(StandardCharsets.UTF_8);
        if (raw.length == 0) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "AppSecret 不能为空");
        }
        byte[] seed = new byte[32];
        for (int i = 0; i < 32; i++) {
            seed[i] = raw[i % raw.length];
        }
        return seed;
    }
}
