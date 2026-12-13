package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * QQ 可复用消息模板实体（对应表：qq_message_templates）
 */
@Data
@TableName("qq_message_templates")
public class QqMessageTemplateEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String name;

    private String messageTemplate;

    private String templateVariables;

    private Instant createdAt;

    private Instant updatedAt;
}
