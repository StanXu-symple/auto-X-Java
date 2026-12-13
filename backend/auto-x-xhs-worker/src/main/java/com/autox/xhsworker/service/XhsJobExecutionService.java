package com.autox.xhsworker.service;

import com.autox.api.dto.XhsJobSubmitRequestDTO;
import com.autox.api.vo.XhsJobStatusVO;
import com.autox.api.vo.XhsVerificationVO;
import com.autox.api.vo.XhsWorkerStatusVO;
import com.autox.common.vo.MessageVO;
import com.autox.xhsworker.vo.WorkerHealthVO;

/**
 * 小红书与浏览器任务执行编排业务服务接口（面向接口编程）
 */
public interface XhsJobExecutionService {

    /**
     * 查询执行器当前在线状态、浏览器运行时安装情况与活跃任务负载
     *
     * @return 执行器运行状态视图对象
     */
    XhsWorkerStatusVO getWorkerStatus();

    /**
     * 获取执行器进程存活探针状态
     *
     * @return 存活健康视图对象
     */
    WorkerHealthVO getLiveHealth();

    /**
     * 获取执行器依赖（PostgreSQL 数据库与浏览器运行时）就绪探针状态
     *
     * @return 就绪健康视图对象
     */
    WorkerHealthVO getReadyHealth();

    /**
     * 提交浏览器任务（支持幂等指纹校验、同步阻塞等待模式与异步后台投递模式）
     *
     * @param request 任务提交请求 DTO
     * @return 任务当前或最终执行状态视图对象
     */
    XhsJobStatusVO submitJob(XhsJobSubmitRequestDTO request);

    /**
     * 按任务 ID 查询持久化任务状态与结果元数据
     *
     * @param jobId 业务幂等任务 ID
     * @return 任务状态视图对象
     */
    XhsJobStatusVO getJobStatus(String jobId);

    /**
     * 读取指定已完成 X 原帖截图任务的本地 PNG 二进制字节流
     *
     * @param jobId 截图任务 ID
     * @return PNG 图像原始字节数组
     */
    byte[] loadCapturedScreenshotBytes(String jobId);

    /**
     * 查询指定管理员在小红书发布期间触发的安全扫码验证二维码
     *
     * @param adminId 管理员主键 ID
     * @param version 客户端当前已缓存的二维码版本号（可选）
     * @return 二维码轮询视图对象
     */
    XhsVerificationVO getVerificationQr(Integer adminId, String version);

    /**
     * 回收指定管理员的内存持久化浏览器上下文（保留磁盘用户资料目录）
     *
     * @param adminId 管理员主键 ID
     * @return 回收操作提示消息
     */
    MessageVO recycleBrowser(Integer adminId);
}
