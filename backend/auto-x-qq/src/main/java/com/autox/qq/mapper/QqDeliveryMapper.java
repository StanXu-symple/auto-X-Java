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

    /** 发送前确认记录仍归当前消费者且租约有效。 */
    boolean ownsDelivery(@Param("id") Long id, @Param("token") String token);

    /** 只回写本次抢占的结果，禁止覆盖已止发或重新分配的记录。 */
    int finishDelivery(@Param("row") QqDeliveryEntity row, @Param("token") String token);

    int deleteByTaskId(@Param("taskId") Integer taskId);

    int deleteAllDeliveries();
}
