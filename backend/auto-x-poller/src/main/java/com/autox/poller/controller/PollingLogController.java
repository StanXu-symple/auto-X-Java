package com.autox.poller.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.constant.DatePatternConstants;
import com.autox.common.vo.MessageVO;
import com.autox.common.vo.PaginatedVO;
import com.autox.poller.service.PollingLogService;
import com.autox.poller.vo.PollingRunVO;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Auto-X 轮询执行记录审计日志控制器
 */
@RestController
@RequestMapping({
        ApiPathConstants.API_V1_PREFIX + "/polling-logs",
        ApiPathConstants.API_V1_PREFIX + "/poll-runs"
})
public class PollingLogController {

    private final PollingLogService pollingLogService;

    public PollingLogController(PollingLogService pollingLogService) {
        this.pollingLogService = pollingLogService;
    }

    @GetMapping
    public PaginatedVO<PollingRunVO> queryLogs(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize,
            @RequestParam(name = "monitored_user_id", required = false) Integer monitoredUserId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "trigger", required = false) String trigger,
            @RequestParam(name = "started_after", required = false) String startedAfter,
            @RequestParam(name = "started_before", required = false) String startedBefore) {
        return pollingLogService.listLogs(
                page,
                pageSize,
                monitoredUserId,
                status,
                trigger,
                parseFlexibleTime(startedAfter, false),
                parseFlexibleTime(startedBefore, true)
        );
    }

    @DeleteMapping("/{id}")
    public MessageVO removeLog(@PathVariable("id") Long id) {
        pollingLogService.deleteById(id);
        return MessageVO.of("轮询记录已删除");
    }

    @DeleteMapping
    public MessageVO removeAllLogs() {
        pollingLogService.clearAll();
        return MessageVO.of("轮询记录已清空");
    }

    private Instant parseFlexibleTime(String raw, boolean endOfDay) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() == 10) {
            LocalDate date = LocalDate.parse(trimmed);
            return endOfDay
                    ? date.plusDays(1).atStartOfDay(DatePatternConstants.UTC_ZONE).toInstant().minusMillis(1)
                    : date.atStartOfDay(DatePatternConstants.UTC_ZONE).toInstant();
        }
        return Instant.parse(trimmed);
    }
}
