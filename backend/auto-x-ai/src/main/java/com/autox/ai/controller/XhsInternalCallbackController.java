package com.autox.ai.controller;

import com.autox.ai.service.ArticlePublishService;
import com.autox.api.dto.XhsCompletionNotifyDTO;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import org.springframework.web.bind.annotation.*;

/**
 * 服务间内部回调接收控制器：接收 xhs-worker OpenFeign 发来的任务终态完成通知
 */
@RestController
@RequestMapping(ApiPathConstants.INTERNAL_API_V1_PREFIX)
public class XhsInternalCallbackController {

    private final ArticlePublishService articlePublishService;

    public XhsInternalCallbackController(ArticlePublishService articlePublishService) {
        this.articlePublishService = articlePublishService;
    }

    @PostMapping("/xhs/jobs/{jobId}/completion")
    public MessageVO receiveXhsCompletion(@PathVariable("jobId") String jobId,
                                          @RequestBody(required = false) XhsCompletionNotifyDTO body) {
        articlePublishService.handleXhsCompletionCallback(jobId);
        return MessageVO.of("小红书任务完成回调已权威核验处理");
    }
}
