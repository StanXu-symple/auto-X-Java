package com.autox.poller.components;

import com.autox.common.components.JsonComponent;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.poller.config.TwscrapeProperties;
import com.autox.poller.enums.XProviderTypeEnum;
import com.autox.poller.exception.XQueryException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static com.autox.poller.constant.TwscrapeConstants.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** 使用与原项目 twscrape 相同的网页端用户和时间线查询，不依赖旧版设置接口。 */
@Component
public class TwscrapeClientImpl implements XDataSourceClient {
    private final JsonComponent json;
    private final TwscrapeProperties properties;
    private final HttpClient http;

    @Autowired
    public TwscrapeClientImpl(JsonComponent json, TwscrapeProperties properties) {
        this(json, properties, HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
    }

    TwscrapeClientImpl(JsonComponent json, TwscrapeProperties properties, HttpClient http) {
        this.json = json;
        this.properties = properties;
        this.http = http;
    }

    @Override
    public XProviderTypeEnum supportedProvider() {
        return XProviderTypeEnum.TWSCRAPE;
    }

    @Override
    public String verifyCredential(String credential) {
        resolveUserByUsername(credential, PROBE_USER);
        return "twscrape 用户查询验证通过";
    }

    @Override
    public ResolvedXUser resolveUserByUsername(String credential, String username) {
        JsonNode user = query(credential, properties.getUserQueryId(), USER,
                Map.of("screen_name", username, "withSafetyModeUserFields", true));
        String id = user.path("rest_id").asText("");
        if (!NUMERIC_ID.matcher(id).matches()) {
            throw invalid("未找到可访问的 X 账号或用户响应缺少数字 ID");
        }
        JsonNode legacy = user.path("legacy");
        JsonNode core = user.path("core");
        return ResolvedXUser.builder().xUserId(id)
                .username(core.path("screen_name").asText(legacy.path("screen_name").asText(username)))
                .displayName(core.path("name").asText(legacy.path("name").asText(username)))
                .avatarUrl(user.at("/avatar/image_url").asText(legacy.path("profile_image_url_https").asText(null)))
                .build();
    }

    @Override
    public FetchedTweetPage fetchUserTimeline(String credential, TimelineFetchRequest request) {
        boolean replies = request.isIncludeReplies();
        Map<String, Object> args = new HashMap<>();
        args.put("userId", request.getXUserId());
        args.put("count", request.getMaxResults());
        args.put("includePromotedContent", false);
        args.put("withVoice", true);
        args.put("withV2Timeline", true);
        args.put(replies ? "withCommunity" : "withQuickPromoteEligibilityTweetFields", true);
        if (request.getPaginationToken() != null) {
            args.put("cursor", request.getPaginationToken());
        }
        JsonNode user = query(credential, replies ? properties.getRepliesQueryId() : properties.getTweetsQueryId(),
                replies ? REPLIES : POSTS, args);
        return TwscrapeTimeline.parse(user, request);
    }

    private JsonNode query(String credential, String id, String operation, Map<String, Object> variables) {
        if (!QUERY_ID.matcher(id).matches()) {
            throw invalid(operation + " 查询标识配置无效");
        }
        JsonNode cookies = readJson(credential, true);
        String token = cookie(cookies, "auth_token");
        String csrf = cookie(cookies, "ct0");
        String url = BASE + id + "/" + operation + "?variables=" + URLEncoder.encode(json.toJson(variables), UTF_8)
                + "&features=" + URLEncoder.encode(FEATURES, UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + X_WEB_PUBLIC_BEARER)
                .header(CSRF, csrf).header(AUTH_TYPE, "OAuth2Session").header(ACTIVE_USER, "yes")
                .header(HttpHeaders.COOKIE, "auth_token=" + token + "; ct0=" + csrf).GET().build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
            int status = response.statusCode();
            JsonNode body = status == 200 ? readJson(response.body(), false) : null;
            if (body != null && body.path("errors").isEmpty()) {
                return body.at("/data/user/result");
            }
            int code = body == null ? 0 : body.at("/errors/0/code").asInt();
            String message = "twscrape " + operation + " HTTP " + status;
            if (status == 429 || code == 88) {
                throw new XQueryException(ErrorCodeEnum.RATE_LIMITED, message + " 请求限流", status, resetAt(response));
            }
            if (status == 401 || status == 403 || code == 32 || code == 89 || code == 215) {
                throw new XQueryException(ErrorCodeEnum.UNAUTHORIZED, message + " 会话被拒绝或受限", status, null);
            }
            String hint = status == 404 ? " 接口未找到，请核对查询标识" : " 查询失败";
            if (code != 0) hint += "（上游错误码 " + code + "）";
            throw new XQueryException(ErrorCodeEnum.UPSTREAM_ERROR, message + hint, status, null);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw invalid(operation + " 请求被中断");
        } catch (IOException ex) {
            throw invalid(operation + " 网络请求失败：" + ex.getClass().getSimpleName());
        }
    }

    private Instant resetAt(HttpResponse<?> response) {
        try {
            return response.headers().firstValue(RESET).map(Long::parseLong).map(Instant::ofEpochSecond).orElse(null);
        } catch (NumberFormatException | DateTimeException ex) {
            return null;
        }
    }

    private JsonNode readJson(String value, boolean credential) {
        try {
            JsonNode node = json.getObjectMapper().readTree(value);
            if (node != null && node.isObject()) return node;
        } catch (IOException | IllegalArgumentException ignored) {
            // 解析异常可能携带原始凭据或响应片段，不向日志传播。
        }
        if (credential) throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "twscrape 凭据格式错误");
        throw invalid("上游未返回有效的 JSON 对象");
    }

    private String cookie(JsonNode cookies, String key) {
        String value = cookies.path(key).textValue();
        if (value == null || !COOKIE_VALUE.matcher(value).matches()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "twscrape 凭据缺少有效的 " + key);
        }
        return value;
    }

    static BusinessException invalid(String message) {
        return new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "twscrape " + message);
    }
}
