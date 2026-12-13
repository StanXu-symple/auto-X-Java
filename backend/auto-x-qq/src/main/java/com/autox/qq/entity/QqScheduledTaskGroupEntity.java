package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * QQ 定时任务关联目标群实体（对应表：qq_scheduled_task_groups）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("qq_scheduled_task_groups")
public class QqScheduledTaskGroupEntity {

    private Integer taskId;

    private Integer botId;

    private String groupOpenid;
}
