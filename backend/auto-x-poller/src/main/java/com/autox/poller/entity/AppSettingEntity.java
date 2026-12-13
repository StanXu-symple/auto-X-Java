package com.autox.poller.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 全局键值设置实体（对应表：app_settings）
 */
@Data
@TableName("app_settings")
public class AppSettingEntity {

    @TableId(value = "key", type = IdType.INPUT)
    private String key;

    private String value;

    private Instant updatedAt;
}
