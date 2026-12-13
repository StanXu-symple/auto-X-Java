package com.autox.poller.service;

import com.autox.poller.vo.DashboardSummaryVO;

/**
 * 仪表盘概览聚合服务接口（面向接口编程）
 */
public interface DashboardService {

    /**
     * 聚合构建仪表盘核心业务统计数据
     */
    DashboardSummaryVO getSummary();
}
