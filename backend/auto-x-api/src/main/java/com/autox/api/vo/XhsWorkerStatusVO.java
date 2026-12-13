package com.autox.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 小红书独立执行器运行状态视图对象
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class XhsWorkerStatusVO {

    /**
     * 浏览器运行时是否已就绪安装
     */
    private boolean installed;

    /**
     * 执行器服务是否连通正常
     */
    private boolean connected;

    /**
     * 浏览器会话池配置上限
     */
    private int browserPoolSize;

    /**
     * 当前正在执行中的任务数量
     */
    private int activeJobs;

    /**
     * 执行器在线状态标识
     */
    private String workerStatus;

    /**
     * 状态说明描述
     */
    private String message;
}
