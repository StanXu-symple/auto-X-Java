package com.autox.poller.components;

import com.autox.common.components.JsonComponent;
import com.autox.common.constant.HeaderConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.TweetTypeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.poller.constant.PollingConstants;
import com.autox.poller.enums.XProviderTypeEnum;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * 官方 X API v2 数据源客户端实现类
 * 使用 JDK 17 原生 HttpClient 请求 /2/users/by/username/{username} 与 /2/users/{id}/tweets，
 * 支持 X 429 速率限制头 x-rate-limit-reset 提取、分页游标透传及推文类型（原创/回复/转推）自动分类
 */
@Component
public class OfficialXApiClientImpl implements XDataSourceClient {

    private final JsonComponent jsonComponent;
    private final HttpClient httpClient;

    public OfficialXApiClientImpl(JsonComponent jsonComponent) {
        this.jsonComponent = jsonComponent;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    @Override
    public XProviderTypeEnum supportedProvider() {
        return XProviderTypeEnum.OFFICIAL_API;
    }

    @Override
    public String verifyCredential(String decryptedCredential) {
        URI uri = URI.create(PollingConstants.X_OFFICIAL_API_BASE_URL + "/users/by/username/X?user.fields=id,name,username");
        HttpResponse<String> response = sendBearerGet(uri, decryptedCredential);
        if (response.statusCode() == 200) {
            return "官方 X API v2 Bearer Token 验证通过";
        }
        if (response.statusCode() == 401 || response.statusCode() == 403) {
            throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "Bearer Token 无效或无 API 访问权限（HTTP " + response.statusCode() + "）");
        }
        if (response.statusCode() == 429) {
            return "Token 有效（当前处于 X API 限流窗口期 HTTP 429）";
        }
        throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "官方 X API 校验响应异常: HTTP " + response.statusCode());
    }

    @Override
    public ResolvedXUser resolveUserByUsername(String decryptedCredential, String username) {
        URI uri = UriComponentsBuilder.fromUriString(PollingConstants.X_OFFICIAL_API_BASE_URL)
                .pathSegment("users", "by", "username", username)
                .queryParam("user.fields", "id,name,username,profile_image_url")
                .build()
                .encode()
                .toUri();
        HttpResponse<String> response = sendBearerGet(uri, decryptedCredential);
        if (response.statusCode() != 200) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR,
                    "解析 X 用户名 @" + username + " 失败（HTTP " + response.statusCode() + "）");
        }
        JsonNode root = jsonComponent.fromJson(response.body(), JsonNode.class);
        JsonNode data = root != null ? root.get("data") : null;
        if (data == null || data.get("id") == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "X 平台未找到公开账号 @" + username);
        }
        return ResolvedXUser.builder()
                .xUserId(data.path("id").asText())
                .username(data.path("username").asText(username))
                .displayName(data.path("name").asText(username))
                .avatarUrl(data.path("profile_image_url").asText(null))
                .build();
    }

    @Override
    public FetchedTweetPage fetchUserTimeline(String decryptedCredential, TimelineFetchRequest request) {
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString(PollingConstants.X_OFFICIAL_API_BASE_URL)
                .pathSegment("users", request.getXUserId(), "tweets")
                .queryParam("max_results", Math.max(5, Math.min(request.getMaxResults(), 100)))
                .queryParam("tweet.fields", "id,text,author_id,created_at,conversation_id,lang,public_metrics,entities,attachments,referenced_tweets")
                .queryParam("expansions", "attachments.media_keys")
                .queryParam("media.fields", "media_key,type,url,preview_image_url");

        StringJoiner excludes = new StringJoiner(",");
        if (!request.isIncludeReplies()) {
            excludes.add("replies");
        }
        if (!request.isIncludeRetweets()) {
            excludes.add("retweets");
        }
        if (excludes.length() > 0) {
            builder.queryParam("exclude", excludes.toString());
        }
        if (request.getSinceId() != null && !request.getSinceId().isBlank()) {
            builder.queryParam("since_id", request.getSinceId());
        } else if (request.getStartTime() != null) {
            builder.queryParam("start_time", request.getStartTime().toString());
        }
        if (request.getPaginationToken() != null && !request.getPaginationToken().isBlank()) {
            builder.queryParam("pagination_token", request.getPaginationToken());
        }

        HttpResponse<String> response = sendBearerGet(builder.build().encode().toUri(), decryptedCredential);
        Instant resetAt = parseRateLimitReset(response);
        if (response.statusCode() == 429) {
            return FetchedTweetPage.builder()
                    .tweets(List.of())
                    .httpStatus(429)
                    .rateLimitResetAt(resetAt != null ? resetAt : Instant.now().plusSeconds(300))
                    .build();
        }
        if (response.statusCode() != 200) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR,
                    "拉取时间线失败（HTTP " + response.statusCode() + "）");
        }

        JsonNode root = jsonComponent.fromJson(response.body(), JsonNode.class);
        List<FetchedTweetItem> items = new ArrayList<>();
        if (root != null && root.has("data") && root.get("data").isArray()) {
            for (JsonNode node : root.get("data")) {
                items.add(parseTweetNode(node, request.getXUserId()));
            }
        }
        JsonNode meta = root != null ? root.path("meta") : null;
        String newestId = meta != null && meta.hasNonNull("newest_id") ? meta.get("newest_id").asText() : null;
        String nextToken = meta != null && meta.hasNonNull("next_token") ? meta.get("next_token").asText() : null;

        return FetchedTweetPage.builder()
                .tweets(items)
                .newestId(newestId)
                .nextToken(nextToken)
                .httpStatus(200)
                .rateLimitResetAt(resetAt)
                .build();
    }

    private FetchedTweetItem parseTweetNode(JsonNode node, String fallbackAuthorId) {
        JsonNode metrics = node.path("public_metrics");
        JsonNode referenced = node.get("referenced_tweets");
        String tweetType = classifyTweetType(referenced);
        Instant postedAt = Instant.now();
        if (node.hasNonNull("created_at")) {
            try {
                postedAt = Instant.parse(node.get("created_at").asText());
            } catch (Exception ignored) {
            }
        }
        return FetchedTweetItem.builder()
                .tweetId(node.path("id").asText())
                .authorId(node.path("author_id").asText(fallbackAuthorId))
                .text(node.path("text").asText(""))
                .tweetType(tweetType)
                .lang(node.hasNonNull("lang") ? node.get("lang").asText() : null)
                .conversationId(node.hasNonNull("conversation_id") ? node.get("conversation_id").asText() : null)
                .postedAt(postedAt)
                .likeCount(metrics.path("like_count").asInt(0))
                .retweetCount(metrics.path("retweet_count").asInt(0))
                .replyCount(metrics.path("reply_count").asInt(0))
                .quoteCount(metrics.path("quote_count").asInt(0))
                .bookmarkCount(metrics.path("bookmark_count").asInt(0))
                .impressionCount(metrics.path("impression_count").asLong(0L))
                .entitiesJson(node.hasNonNull("entities") ? jsonComponent.toJson(node.get("entities")) : null)
                .attachmentsJson(node.hasNonNull("attachments") ? jsonComponent.toJson(node.get("attachments")) : null)
                .referencedTweetsJson(referenced != null && !referenced.isNull() ? jsonComponent.toJson(referenced) : null)
                .rawPayloadJson(jsonComponent.toJson(node))
                .build();
    }

    private String classifyTweetType(JsonNode referenced) {
        if (referenced == null || !referenced.isArray()) {
            return TweetTypeEnum.ORIGINAL.getCode();
        }
        for (JsonNode ref : referenced) {
            String type = ref.path("type").asText("");
            if ("retweeted".equalsIgnoreCase(type)) {
                return TweetTypeEnum.RETWEET.getCode();
            }
            if ("replied_to".equalsIgnoreCase(type)) {
                return TweetTypeEnum.REPLY.getCode();
            }
        }
        return TweetTypeEnum.ORIGINAL.getCode();
    }

    private Instant parseRateLimitReset(HttpResponse<String> response) {
        return response.headers().firstValue("x-rate-limit-reset")
                .map(val -> {
                    try {
                        return Instant.ofEpochSecond(Long.parseLong(val.trim()));
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                })
                .orElse(null);
    }

    private HttpResponse<String> sendBearerGet(URI uri, String bearerToken) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header(HeaderConstants.AUTHORIZATION, HeaderConstants.BEARER_PREFIX + bearerToken.trim())
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(25))
                    .GET()
                    .build();
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "连接官方 X API 网络失败: " + ex.getMessage());
        }
    }
}
