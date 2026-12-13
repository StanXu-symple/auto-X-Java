package com.autox.api.feign;

import com.autox.api.config.FeignInternalClientConfig;
import com.autox.api.dto.XhsJobSubmitRequestDTO;
import com.autox.api.vo.XhsJobStatusVO;
import com.autox.api.vo.XhsVerificationVO;
import com.autox.api.vo.XhsWorkerStatusVO;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.constant.NacosConstants;
import com.autox.common.vo.MessageVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 小红书独立执行器（xsentinel-xhs-worker）OpenFeign 客户端接口
 * 通过 Nacos 3 服务发现自动解析目标执行器实例，由主后端服务调用
 */
@FeignClient(
        name = NacosConstants.XHS_WORKER_SERVICE_NAME,
        contextId = "xhsWorkerFeignClient",
        path = ApiPathConstants.WORKER_V1_PREFIX,
        configuration = FeignInternalClientConfig.class
)
public interface XhsWorkerFeignClient {

    /**
     * 查询执行器状态与浏览器池信息
     */
    @GetMapping("/status")
    XhsWorkerStatusVO getWorkerStatus();

    /**
     * 提交浏览器任务（登录态保存、小红书图文发布、X 原帖截图）
     */
    @PostMapping("/jobs")
    XhsJobStatusVO submitJob(@RequestBody XhsJobSubmitRequestDTO request);

    /**
     * 查询指定任务的执行状态与结果
     */
    @GetMapping("/jobs/{jobId}")
    XhsJobStatusVO getJobStatus(@PathVariable("jobId") String jobId);

    /**
     * 下载成功截图任务的 PNG 二进制字节
     */
    @GetMapping(value = "/jobs/{jobId}/screenshot", produces = MediaType.IMAGE_PNG_VALUE)
    byte[] downloadScreenshot(@PathVariable("jobId") String jobId);

    /**
     * 轮询指定管理员在发布过程中触发的小红书安全验证二维码
     */
    @GetMapping("/verification/{adminId}")
    XhsVerificationVO getVerificationQr(@PathVariable("adminId") Integer adminId,
                                        @RequestParam(value = "version", required = false) String version);

    /**
     * 回收指定管理员的持久化浏览器实例（保留磁盘登录配置）
     */
    @DeleteMapping("/browsers/xhs/{adminId}")
    MessageVO recycleBrowser(@PathVariable("adminId") Integer adminId);
}
