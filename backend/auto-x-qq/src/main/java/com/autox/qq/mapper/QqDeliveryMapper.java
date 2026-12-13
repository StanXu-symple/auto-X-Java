package com.autox.qq.mapper;

import com.autox.qq.entity.QqDeliveryEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * QQ 消息投递队列 Mapper 接口（SQL 定义位于 resources/mapper/qq/QqDeliveryMapper.xml）
 */
@Mapper
public interface QqDeliveryMapper extends BaseMapper<QqDeliveryEntity> {

    /**
     * 基于 idempotency_key 唯一约束幂等写入投递队列
     */
    int insertDeliveryIdempotent(QqDeliveryEntity entity);

    /**
     * 原子抢占到期可发送的 QQ 投递记录
     */
    List<QqDeliveryEntity> claimDueDeliveries(@Param("now") Instant now,
                                              @Param("leaseUntil") Instant leaseUntil,
                                              @Param("claimToken") String claimToken,
                                              @Param("claimedBy") String claimedBy,
                                              @Param("limit") int limit);

    int deleteByTaskId(@Param("taskId") Integer taskId);

    int deleteAllDeliveries();
}
