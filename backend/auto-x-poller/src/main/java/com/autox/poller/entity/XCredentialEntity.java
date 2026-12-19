package com.autox.poller.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * X 数据源加密凭据实体（对应表：x_credentials）
 */
@Data
@TableName("x_credentials")
public class XCredentialEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private Integer id;

    private String credentialType;

    private String encryptedValue;

    private String tokenHint;

    private String tokenFingerprint;

    private String acquisitionMethod;

    private String verificationStatus;

    private Integer version;

    private Instant lastVerifiedAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String lastError;

    private Instant createdAt;

    private Instant updatedAt;
}
