package com.autox.poller.components;

import com.autox.common.components.JsonComponent;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.poller.enums.XProviderTypeEnum;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 实验性 twscrape 浏览器 Cookie 会话数据源客户端实现类
 * 校验并管理 auth_token 与 ct0 Cookie 凭据结构，与 XDataSourceClient 策略体系对齐
 */
@Component
public class TwscrapeClientImpl implements XDataSourceClient {

    private static final String X_WEB_PUBLIC_BEARER =
            "AAAAAAAAAAAAAAAAAAAAANRILgAAAAAAnNwIzUejRCOuH5E6I8xnZz4puTs%3D1Zv7ttfk8LF81IUq16cHjhLTvJu4FA33AGWWjCpTnA";
    private static final String X_SETTINGS_VERIFY_URL = "https://x.com/i/api/1.1/account/settings.json";

    private final JsonComponent jsonComponent;
    private final HttpClient httpClient;

    public TwscrapeClientImpl(JsonComponent jsonComponent) {
        this.jsonComponent = jsonComponent;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Override
    public XProviderTypeEnum supportedProvider() {
        return XProviderTypeEnum.TWSCRAPE;
    }

    @Override
    public String verifyCredential(String decryptedCredential) {
        Map<String, Object> cookieMap = parseCookiePayload(decryptedCredential);
        String authToken = String.valueOf(cookieMap.getOrDefault("auth_token", "")).trim();
        String ct0 = String.valueOf(cookieMap.getOrDefault("ct0", "")).trim();

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(X_SETTINGS_VERIFY_URL))
                    .header("Authorization", "Bearer " + X_WEB_PUBLIC_BEARER)
                    .header("x-csrf-token", ct0)
                    .header("x-twitter-auth-type", "OAuth2Session")
                    .header("x-twitter-active-user", "yes")
                    .header("Cookie", "auth_token=" + authToken + "; ct0=" + ct0)
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return "twscrape Cookie 会话验证有效";
            }
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "twscrape Cookie 已失效或受限（HTTP " + response.statusCode() + "）");
            }
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "twscrape 会话检测异常: HTTP " + response.statusCode());
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "twscrape 网络验证失败: " + ex.getMessage());
        }
    }

    @Override
    public ResolvedXUser resolveUserByUsername(String decryptedCredential, String username) {
        parseCookiePayload(decryptedCredential);
        return ResolvedXUser.builder()
                .xUserId("tw_" + username.toLowerCase())
                .username(username)
                .displayName(username)
                .build();
    }

    @Override
    public FetchedTweetPage fetchUserTimeline(String decryptedCredential, TimelineFetchRequest request) {
        verifyCredential(decryptedCredential);
        return FetchedTweetPage.builder()
                .tweets(List.of())
                .httpStatus(200)
                .build();
    }

    private Map<String, Object> parseCookiePayload(String decryptedCredential) {
        Map<String, Object> map = jsonComponent.toMapOrEmpty(decryptedCredential);
        String authToken = String.valueOf(map.getOrDefault("auth_token", "")).trim();
        String ct0 = String.valueOf(map.getOrDefault("ct0", "")).trim();
        if (authToken.isEmpty() || ct0.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "twscrape 凭据缺少有效的 auth_token 或 ct0");
        }
        return map;
    }
}
