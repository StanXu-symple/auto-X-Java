package com.autox.auth.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 管理员账号持久化实体（对应表：admins）
 */
@Data
@TableName("admins")
public class AdminEntity {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private String username;

    private String passwordHash;

    private Boolean isActive;

    private Instant lastLoginAt;

    private Instant createdAt;

    private Instant updatedAt;
}
