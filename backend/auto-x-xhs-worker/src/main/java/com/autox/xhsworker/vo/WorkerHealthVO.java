package com.autox.xhsworker.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 小红书独立执行器健康探针响应视图对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkerHealthVO {

    /**
     * 健康状态标识（ok / not_ready）
     */
    private String status;

    /**
     * 服务注册名称
     */
    private String service;

    /**
     * 数据库连通性是否正常
     */
    private Boolean databaseReady;

    /**
     * Playwright 浏览器运行时是否已安装就绪
     */
    private Boolean browserRuntimeReady;

    /**
     * 当前活跃任务数
     */
    private Integer activeJobs;

    /**
     * 响应生成时间（UTC）
     */
    private Instant timestamp;
}
