package com.autox.api.feign;

import com.autox.api.config.FeignInternalClientConfig;
import com.autox.api.dto.XhsCompletionNotifyDTO;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.constant.NacosConstants;
import com.autox.common.vo.MessageVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 主后端服务（xsentinel-backend）内部回调 OpenFeign 客户端接口
 * 由 xhs-worker 独立服务在异步发布任务到达终态后调用，通知主服务更新发布分发及文章记录
 */
@FeignClient(
        name = NacosConstants.BACKEND_SERVICE_NAME,
        contextId = "backendCallbackFeignClient",
        path = ApiPathConstants.INTERNAL_API_V1_PREFIX,
        configuration = FeignInternalClientConfig.class
)
public interface BackendCallbackFeignClient {

    /**
     * 通知主后端指定小红书发布任务已进入终态
     */
    @PostMapping("/xhs/jobs/{jobId}/completion")
    MessageVO notifyXhsJobCompletion(@PathVariable("jobId") String jobId,
                                     @RequestBody XhsCompletionNotifyDTO body);
}
