package com.autox.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 认证与安全事件审计实体（对应表：service_auth_audit）
 */
@Data
@TableName("service_auth_audit")
public class ServiceAuthAuditEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String eventType;

    private String actorType;

    private String actorId;

    private String subject;

    private String audience;

    private String sid;

    private String jti;

    private Boolean success;

    private String remoteAddress;

    private String details;

    private Instant createdAt;
}
