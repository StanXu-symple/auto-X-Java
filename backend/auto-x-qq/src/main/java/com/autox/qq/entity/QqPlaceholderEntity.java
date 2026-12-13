package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * QQ 模板占位符字段映射实体（对应表：qq_placeholders）
 */
@Data
@TableName("qq_placeholders")
public class QqPlaceholderEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String placeholder;

    private String sourceField;

    private Instant createdAt;

    private Instant updatedAt;
}
