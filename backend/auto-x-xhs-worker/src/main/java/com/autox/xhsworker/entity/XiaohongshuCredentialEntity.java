package com.autox.xhsworker.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 小红书管理员登录凭据持久化实体（对应表：xiaohongshu_credentials）
 */
@Data
@TableName("xiaohongshu_credentials")
public class XiaohongshuCredentialEntity {

    /**
     * 归属管理员主键 ID
     */
    @TableId(value = "admin_id", type = IdType.INPUT)
    private Integer adminId;

    /**
     * AES-256-GCM 加密后的小红书 a1 Cookie 密文
     */
    private String encryptedA1;

    /**
     * AES-256-GCM 加密后的小红书 web_session Cookie 密文
     */
    private String encryptedWebSession;

    /**
     * 凭据版本号（每次更新递增，用于触发持久化浏览器上下文重新注入 Cookie）
     */
    private Integer version;

    /**
     * 创建时间（UTC）
     */
    private Instant createdAt;

    /**
     * 最后更新时间（UTC）
     */
    private Instant updatedAt;
}
