package com.autox.poller.mapper;

import com.autox.poller.entity.MonitoredUserEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * X 监听账号 Mapper 接口（SQL 定义位于 resources/mapper/monitor/MonitoredUserMapper.xml）
 */
@Mapper
public interface MonitoredUserMapper extends BaseMapper<MonitoredUserEntity> {

    /**
     * 按用户名查询监听账号
     */
    MonitoredUserEntity selectByUsername(@Param("username") String username);

    /**
     * 查询所有已到期且处于活跃状态的待轮询账号（基于 PostgreSQL FOR UPDATE SKIP LOCKED 抢占锁）
     */
    List<MonitoredUserEntity> claimDueUsersForPolling(@Param("now") Instant now,
                                                      @Param("nextLeaseTime") Instant nextLeaseTime,
                                                      @Param("limit") int limit);

    /**
     * 统计指定监听账号已采集的推文总数
     */
    long countTweetsByUserId(@Param("monitoredUserId") Integer monitoredUserId);
}
