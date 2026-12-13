package com.autox.qq.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * QQ 开放平台机器人账号实体（对应表：qq_bot_accounts）
 */
@Data
@TableName("qq_bot_accounts")
public class QqBotAccountEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String name;

    private String appId;

    private String encryptedAppSecret;

    private String secretHint;

    private String secretFingerprint;

    private Boolean isEnabled;

    private String verificationStatus;

    private Integer version;

    private Instant lastVerifiedAt;

    private String lastError;

    private Instant createdAt;

    private Instant updatedAt;
}
