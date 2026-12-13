package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * QQ 群通知目标与监听账号多对多订阅关联实体（对应表：qq_target_subscriptions）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("qq_target_subscriptions")
public class QqTargetSubscriptionEntity {

    private Integer targetId;

    private Integer monitoredUserId;

    private Instant createdAt;
}
