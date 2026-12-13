package com.autox.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 令牌吊销黑名单记录实体（对应表：service_auth_revocations）
 */
@Data
@TableName("service_auth_revocations")
public class ServiceAuthRevocationEntity {

    @TableId(value = "jti", type = IdType.INPUT)
    private String jti;

    private String sid;

    private Instant expiresAt;

    private Instant revokedAt;

    private String reason;
}
