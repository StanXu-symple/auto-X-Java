package com.autox.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 管理员登录会话持久化实体（对应表：service_auth_sessions）
 * 以 PostgreSQL 为权威存储，支持修改密码或退出登录时即时吊销指定或全部会话
 */
@Data
@TableName("service_auth_sessions")
public class ServiceAuthSessionEntity {

    @TableId(value = "sid", type = IdType.INPUT)
    private String sid;

    private Integer adminId;

    private String jti;

    private Instant expiresAt;

    private Instant revokedAt;

    private String revokeReason;

    private Instant createdAt;

    private Instant lastSeenAt;
}
