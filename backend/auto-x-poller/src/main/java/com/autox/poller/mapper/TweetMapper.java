package com.autox.poller.mapper;

import com.autox.poller.entity.TweetEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 采集推文 Mapper 接口（SQL 定义位于 resources/mapper/monitor/TweetMapper.xml）
 */
@Mapper
public interface TweetMapper extends BaseMapper<TweetEntity> {

    /**
     * 幂等插入单条推文（基于 tweet_id 唯一约束冲突忽略），返回受影响行数（1 代表新入库，0 代表已存在）
     */
    int insertTweetIdempotent(TweetEntity entity);

    /**
     * 按 X 平台推文字符串 ID 查询推文
     */
    TweetEntity selectByTweetId(@Param("tweetId") String tweetId);

    /**
     * 查询某作者最近 N 条已采集历史动态（供 AI 创作构建作者上下文使用）
     */
    List<TweetEntity> selectRecentByMonitoredUser(@Param("monitoredUserId") Integer monitoredUserId,
                                                  @Param("limit") int limit);

    /**
     * 统计过去指定时间之后的采集推文数
     */
    long countFetchedAfter(@Param("since") Instant since);
}
