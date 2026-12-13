package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * QQ 定时任务关联机器人实体（对应表：qq_scheduled_task_bots）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("qq_scheduled_task_bots")
public class QqScheduledTaskBotEntity {

    private Integer taskId;

    private Integer botId;
}
