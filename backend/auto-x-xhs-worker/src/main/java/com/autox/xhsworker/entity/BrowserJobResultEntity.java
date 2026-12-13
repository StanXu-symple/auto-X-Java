package com.autox.xhsworker.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.Instant;

/**
 * 小红书与浏览器任务持久结果及完成回调 Outbox 实体（对应表：browser_job_results）
 * <p>
 * 说明：该表采用联合主键 {@code (namespace, job_id)}，仅持久化不可变请求指纹、脱敏后的任务状态与结果元数据，
 * 绝不保存明文 Cookie 或完整文章内容。
 */
@Data
@TableName("browser_job_results")
public class BrowserJobResultEntity {

    /**
     * 结果命名空间（如 xhs）
     */
    private String namespace;

    /**
     * 业务幂等任务唯一 ID
     */
    private String jobId;

    /**
     * 归属管理员 ID（公共原帖截图使用固定虚拟管理员 ID）
     */
    private Integer adminId;

    /**
     * 请求参数与上传媒体内容的 SHA-256 幂等指纹
     */
    private String fingerprint;

    /**
     * 任务状态编码（running / succeeded / failed / uncertain）
     */
    private String state;

    /**
     * 结果元数据 JSON 字符串（对应 PostgreSQL JSONB 列）
     */
    private String data;

    /**
     * 脱敏后的错误描述文本
     */
    private String error;

    /**
     * 受理或执行该任务的执行器实例标识
     */
    private String workerId;

    /**
     * 运行中任务租约过期时间（UTC）
     */
    private Instant leaseExpiresAt;

    /**
     * 下次异常恢复检查时间（UTC）
     */
    private Instant nextRecoveryAt;

    /**
     * 已尝试向主后端发送完成回调的次数
     */
    private Integer callbackAttempts;

    /**
     * 下次允许执行完成回调的时间（UTC，非空表示待回调）
     */
    private Instant nextCallbackAt;

    /**
     * 主后端成功确认接收回调的时间（UTC）
     */
    private Instant callbackDeliveredAt;

    /**
     * 任务开始执行时间（UTC）
     */
    private Instant startedAt;

    /**
     * 任务到达终态时间（UTC）
     */
    private Instant completedAt;

    /**
     * 记录创建时间（UTC）
     */
    private Instant createdAt;

    /**
     * 记录最后更新时间（UTC）
     */
    private Instant updatedAt;
}
