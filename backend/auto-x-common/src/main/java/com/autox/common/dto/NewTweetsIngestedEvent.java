package com.autox.common.dto;

import java.util.Collections;
import java.util.List;

/**
 * 新推文入库领域事件对象
 * 由轮询采集模块通过 Spring ApplicationEventPublisher 发布，供 AI 监听与 QQ 通知等下游模块单向解耦订阅，
 * 彻底消除轮询服务与下游业务服务之间的循环 Bean 依赖
 */
public class NewTweetsIngestedEvent {

    private final List<IngestedTweetEventDTO> tweets;

    public NewTweetsIngestedEvent(List<IngestedTweetEventDTO> tweets) {
        this.tweets = tweets != null ? List.copyOf(tweets) : Collections.emptyList();
    }

    public List<IngestedTweetEventDTO> getTweets() {
        return tweets;
    }
}
