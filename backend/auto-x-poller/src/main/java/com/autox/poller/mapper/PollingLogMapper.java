package com.autox.poller.mapper;

import com.autox.poller.entity.PollingLogEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;

/**
 * 轮询执行日志 Mapper 接口（SQL 定义位于 resources/mapper/monitor/PollingLogMapper.xml）
 */
@Mapper
public interface PollingLogMapper extends BaseMapper<PollingLogEntity> {

    /**
     * 统计指定时间之后指定状态的轮询记录数
     */
    long countSinceByStatus(@Param("since") Instant since, @Param("status") String status);

    /**
     * 清空全部轮询日志记录
     */
    int deleteAllLogs();
}
