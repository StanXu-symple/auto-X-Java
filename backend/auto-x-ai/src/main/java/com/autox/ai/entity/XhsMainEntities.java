package com.autox.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 主服务侧小红书凭据与浏览器任务权威结果读取实体集合
 */
public final class XhsMainEntities {

    private XhsMainEntities() {
    }

    @Data
    @TableName("xiaohongshu_credentials")
    public static class CredentialEntity {
        @TableId(value = "admin_id", type = IdType.INPUT)
        private Integer adminId;
        private String encryptedA1;
        private String encryptedWebSession;
        private Integer version;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @TableName("browser_job_results")
    public static class BrowserJobReadEntity {
        private String namespace;
        private String jobId;
        private Integer adminId;
        private String fingerprint;
        private String state;
        private String data;
        private String error;
        private String workerId;
        private Instant callbackDeliveredAt;
        private Instant startedAt;
        private Instant completedAt;
        private Instant updatedAt;
    }
}
