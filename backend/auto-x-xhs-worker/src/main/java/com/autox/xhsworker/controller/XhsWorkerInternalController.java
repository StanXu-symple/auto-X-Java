package com.autox.xhsworker.controller;

import com.autox.api.dto.XhsJobSubmitRequestDTO;
import com.autox.api.vo.XhsJobStatusVO;
import com.autox.api.vo.XhsVerificationVO;
import com.autox.api.vo.XhsWorkerStatusVO;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import com.autox.xhsworker.service.XhsJobExecutionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/**
 * 小红书独立执行器内部任务 REST 控制器
 * <p>
 * 路由契约与 {@link com.autox.api.feign.XhsWorkerFeignClient} 100% 严格对齐，
 * 所有接口均受 {@link com.autox.xhsworker.interceptor.XhsInternalTokenInterceptor} 内部令牌保护。
 */
@RestController
@RequestMapping(ApiPathConstants.WORKER_V1_PREFIX)
@RequiredArgsConstructor
public class XhsWorkerInternalController {

    private final XhsJobExecutionService jobExecutionService;

    /**
     * 查询独立执行器运行状态与持久化浏览器会话池容量
     *
     * @return 执行器运行状态视图对象
     */
    @GetMapping("/status")
    public XhsWorkerStatusVO getWorkerStatus() {
        return jobExecutionService.getWorkerStatus();
    }

    /**
     * 提交浏览器自动化任务（支持登录态保存 login、小红书图文发布 post、X 原帖截图 x_screenshot）
     *
     * @param request 任务提交请求 DTO
     * @return 任务状态与结果视图对象
     */
    @PostMapping("/jobs")
    public XhsJobStatusVO submitJob(@RequestBody XhsJobSubmitRequestDTO request) {
        return jobExecutionService.submitJob(request);
    }

    /**
     * 查询指定浏览器任务的持久化状态与执行结果
     *
     * @param jobId 业务幂等任务 ID
     * @return 任务状态与结果视图对象
     */
    @GetMapping("/jobs/{jobId}")
    public XhsJobStatusVO getJobStatus(@PathVariable("jobId") String jobId) {
        return jobExecutionService.getJobStatus(jobId);
    }

    /**
     * 下载已完成 X 原帖截图任务的 PNG 原始二进制字节流
     *
     * @param jobId 截图任务 ID
     * @return PNG 字节数组
     */
    @GetMapping(value = "/jobs/{jobId}/screenshot", produces = MediaType.IMAGE_PNG_VALUE)
    public byte[] downloadScreenshot(@PathVariable("jobId") String jobId) {
        return jobExecutionService.loadCapturedScreenshotBytes(jobId);
    }

    /**
     * 轮询指定管理员在发布期间触发的小红书账号安全扫码验证二维码
     *
     * @param adminId 管理员主键 ID
     * @param version 调用方已持有的二维码版本号（版本未变化时响应省略 Base64 图片内容）
     * @return 安全验证二维码轮询响应
     */
    @GetMapping("/verification/{adminId}")
    public XhsVerificationVO getVerificationQr(
            @PathVariable("adminId") Integer adminId,
            @RequestParam(value = "version", required = false) String version) {
        return jobExecutionService.getVerificationQr(adminId, version);
    }

    /**
     * 回收指定管理员的内存持久化浏览器会话实例（保留磁盘用户资料目录）
     *
     * @param adminId 管理员主键 ID
     * @return 操作提示消息
     */
    @DeleteMapping("/browsers/xhs/{adminId}")
    public MessageVO recycleBrowser(@PathVariable("adminId") Integer adminId) {
        return jobExecutionService.recycleBrowser(adminId);
    }
}
