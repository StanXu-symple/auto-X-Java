package com.autox.poller.mapper;

import com.autox.poller.entity.TweetScreenshotEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 推文原帖截图 Mapper 接口（SQL 定义位于 resources/mapper/monitor/TweetScreenshotMapper.xml）
 */
@Mapper
public interface TweetScreenshotMapper extends BaseMapper<TweetScreenshotEntity> {

    /**
     * 幂等创建待截图记录
     */
    int insertPendingIfAbsent(TweetScreenshotEntity entity);

    /**
     * 批量按 tweetId 集合查询截图状态
     */
    List<TweetScreenshotEntity> selectByTweetIds(@Param("tweetIds") List<String> tweetIds);

    /**
     * 原子抢占一条到期的待截图任务
     */
    TweetScreenshotEntity claimOneDueScreenshot(@Param("now") Instant now,
                                                @Param("leaseToken") String leaseToken,
                                                @Param("leaseUntil") Instant leaseUntil);
}
