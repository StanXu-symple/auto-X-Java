package com.autox.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 新推文采集入库后的跨模块通知传输对象
 * 用于解耦轮询模块与下游 AI 监听任务、QQ 群自动推送模块
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestedTweetEventDTO {

    /**
     * 推文表自增主键 ID
     */
    private Long tweetDbId;

    /**
     * X 平台推文字符串状态 ID
     */
    private String tweetId;

    /**
     * 所属监听账号 ID
     */
    private Integer monitoredUserId;

    /**
     * 监听账号用户名（不含 @）
     */
    private String username;

    /**
     * 监听账号显示昵称
     */
    private String displayName;

    /**
     * 推文类型编码（original / reply / retweet）
     */
    private String tweetType;

    /**
     * 推文正文内容
     */
    private String text;

    /**
     * 推文原始发布时间（UTC）
     */
    private Instant postedAt;
}
