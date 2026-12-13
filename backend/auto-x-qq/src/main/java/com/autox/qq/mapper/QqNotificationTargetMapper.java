package com.autox.qq.mapper;

import com.autox.qq.entity.QqNotificationTargetEntity;
import com.autox.qq.entity.QqTargetSubscriptionEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * QQ 群通知目标与订阅关系 Mapper 接口（SQL 定义位于 resources/mapper/qq/QqNotificationTargetMapper.xml）
 */
@Mapper
public interface QqNotificationTargetMapper extends BaseMapper<QqNotificationTargetEntity> {

    int insertTargetWithJson(QqNotificationTargetEntity entity);

    int updateTargetWithJson(QqNotificationTargetEntity entity);

    List<Integer> selectSubscribedUserIds(@Param("targetId") Integer targetId);

    int deleteSubscriptionsByTargetId(@Param("targetId") Integer targetId);

    int insertSubscription(QqTargetSubscriptionEntity entity);
}
