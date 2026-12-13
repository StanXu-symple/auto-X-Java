package com.autox.xhsworker.controller;

import com.autox.xhsworker.constant.XhsWorkerConstants;
import com.autox.xhsworker.service.XhsJobExecutionService;
import com.autox.xhsworker.vo.WorkerHealthVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 小红书独立执行器容器存活与就绪健康探针控制器
 * <p>
 * 挂载于 {@code /health/live} 与 {@code /health/ready}，免内部令牌拦截以便容器编排探针检测，
 * 且严格脱敏不暴露任何数据库连接串或内部路径信息。
 */
@RestController
@RequestMapping(XhsWorkerConstants.HEALTH_BASE_PATH)
@RequiredArgsConstructor
public class XhsWorkerHealthController {

    private final XhsJobExecutionService jobExecutionService;

    /**
     * 存活探针（Liveness Probe）
     *
     * @return HTTP 200 及进程存活状态
     */
    @GetMapping(XhsWorkerConstants.HEALTH_LIVE_SUB_PATH)
    public ResponseEntity<WorkerHealthVO> live() {
        return ResponseEntity.ok(jobExecutionService.getLiveHealth());
    }

    /**
     * 就绪探针（Readiness Probe）
     *
     * @return 数据库就绪时返回 HTTP 200，未就绪时返回 HTTP 503
     */
    @GetMapping(XhsWorkerConstants.HEALTH_READY_SUB_PATH)
    public ResponseEntity<WorkerHealthVO> ready() {
        WorkerHealthVO health = jobExecutionService.getReadyHealth();
        if (!Boolean.TRUE.equals(health.getDatabaseReady())) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(health);
        }
        return ResponseEntity.ok(health);
    }
}
