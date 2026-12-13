package com.autox.common.components;

import com.autox.common.dto.IngestedTweetEventDTO;

import java.util.List;

/**
 * 新推文入库下游分发处理器接口（面向接口编程）
 * 由 AI 监听任务模块与 QQ 群自动通知模块分别实现并注册为 Spring Bean，
 * 轮询模块仅依赖此接口列表，实现模块间零循环依赖解耦
 */
public interface NewTweetIngestedHandler {

    /**
     * 处理单轮采集新入库的推文集合
     *
     * @param newlyInsertedTweets 本次真正新增入库的推文列表（去重后）
     */
    void onNewTweetsIngested(List<IngestedTweetEventDTO> newlyInsertedTweets);
}
