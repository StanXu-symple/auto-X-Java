package com.autox.poller.components;

import com.autox.poller.enums.XProviderTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * X 外部数据源统一读取客户端接口（面向接口编程，策略模式）
 * 官方 X API v2 与实验性 twscrape 模式均实现此接口，轮询器按当前激活 provider 动态路由
 */
public interface XDataSourceClient {

    /**
     * 当前客户端支持的数据源枚举类型
     */
    XProviderTypeEnum supportedProvider();

    /**
     * 测试当前配置凭据的连通有效性
     *
     * @param decryptedCredential 已解密的凭据字符串（Bearer Token 或 Cookie JSON）
     * @return 校验说明信息，若失败则抛出异常
     */
    String verifyCredential(String decryptedCredential);

    /**
     * 根据 X 用户名解析用户信息
     */
    ResolvedXUser resolveUserByUsername(String decryptedCredential, String username);

    /**
     * 分页拉取指定 X 用户的时间线推文
     */
    FetchedTweetPage fetchUserTimeline(String decryptedCredential, TimelineFetchRequest request);

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class ResolvedXUser {
        private String xUserId;
        private String username;
        private String displayName;
        private String avatarUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class TimelineFetchRequest {
        private String xUserId;
        private String username;
        private String sinceId;
        private Instant startTime;
        private String paginationToken;
        private boolean includeReplies;
        private boolean includeRetweets;
        private int maxResults;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class FetchedTweetPage {
        private List<FetchedTweetItem> tweets;
        private String newestId;
        private String nextToken;
        private int httpStatus;
        private Instant rateLimitResetAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class FetchedTweetItem {
        private String tweetId;
        private String authorId;
        private String text;
        private String tweetType;
        private String lang;
        private String conversationId;
        private Instant postedAt;
        private int likeCount;
        private int retweetCount;
        private int replyCount;
        private int quoteCount;
        private int bookmarkCount;
        private long impressionCount;
        private String entitiesJson;
        private String attachmentsJson;
        private String referencedTweetsJson;
        private String rawPayloadJson;
    }
}
