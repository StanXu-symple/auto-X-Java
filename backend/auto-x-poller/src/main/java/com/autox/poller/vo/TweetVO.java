package com.autox.poller.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 采集推文与原帖截图视图对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TweetVO {

    private Long id;

    private String tweetId;

    private Integer monitoredUserId;

    private String username;

    private String displayName;

    private String authorId;

    private String tweetType;

    private String text;

    private String lang;

    private String conversationId;

    private Instant postedAt;

    private Instant fetchedAt;

    private Integer likeCount;

    private Integer retweetCount;

    private Integer replyCount;

    private Integer quoteCount;

    private Integer bookmarkCount;

    private Long impressionCount;

    private Object entities;

    private Object attachments;

    private Object referencedTweets;

    private TweetScreenshotVO screenshot;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TweetScreenshotVO {
        private String status;
        private Integer attempts;
        private String lastError;
        private Instant nextAttemptAt;
        private Instant capturedAt;
        private String authorUsername;
        private String canonicalUrl;
        private Integer width;
        private Integer height;
        private String sha256;
        private String imageUrl;
    }
}
