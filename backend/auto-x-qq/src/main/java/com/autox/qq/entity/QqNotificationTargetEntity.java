package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * QQ 群通知推送目标配置实体（对应表：qq_notification_targets）
 */
@Data
@TableName("qq_notification_targets")
public class QqNotificationTargetEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private Integer botId;

    private String name;

    private String groupOpenid;

    private Boolean isEnabled;

    private Boolean allMonitoredUsers;

    private String listenMode;

    private Integer initialSyncDays;

    private String messageTemplate;

    private String templateVariables;

    private Instant createdAt;

    private Instant updatedAt;
}
