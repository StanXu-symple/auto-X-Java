package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * QQ 定时消息任务实体（对应表：qq_scheduled_tasks）
 */
@Data
@TableName("qq_scheduled_tasks")
public class QqScheduledTaskEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String name;

    private String message;

    private String frequency;

    private Integer intervalValue;

    private String runTime;

    private String weekdays;

    private Integer monthDay;

    private Boolean isEnabled;

    private Instant nextRunAt;

    private Instant lastRunAt;

    private Instant createdAt;

    private Instant updatedAt;
}
