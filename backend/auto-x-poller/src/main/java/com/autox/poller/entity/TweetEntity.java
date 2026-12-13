package com.autox.poller.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 采集推文持久化实体（对应表：tweets）
 */
@Data
@TableName("tweets")
public class TweetEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String tweetId;

    private Integer monitoredUserId;

    private String authorId;

    private String text;

    private String tweetType;

    private String lang;

    private String conversationId;

    private Instant postedAt;

    private Integer likeCount;

    private Integer retweetCount;

    private Integer replyCount;

    private Integer quoteCount;

    private Integer bookmarkCount;

    private Long impressionCount;

    private String entities;

    private String attachments;

    private String referencedTweets;

    private String rawPayload;

    private Instant fetchedAt;
}
