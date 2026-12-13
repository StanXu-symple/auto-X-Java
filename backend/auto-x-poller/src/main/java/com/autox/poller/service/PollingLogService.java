package com.autox.poller.service;

import com.autox.common.vo.PaginatedVO;
import com.autox.poller.vo.PollingRunVO;

import java.time.Instant;
import java.util.List;

/**
 * 轮询执行记录审计服务接口（面向接口编程）
 */
public interface PollingLogService {

    /**
     * 分页查询轮询执行日志
     */
    PaginatedVO<PollingRunVO> listLogs(int page,
                                       int pageSize,
                                       Integer monitoredUserId,
                                       String status,
                                       String trigger,
                                       Instant startedAfter,
                                       Instant startedBefore);

    /**
     * 查询最近 N 条轮询记录（供仪表盘趋势图与列表展示）
     */
    List<PollingRunVO> listRecentRuns(int limit);

    /**
     * 删除单条轮询日志
     */
    void deleteById(Long id);

    /**
     * 清空全部轮询日志
     */
    void clearAll();
}
