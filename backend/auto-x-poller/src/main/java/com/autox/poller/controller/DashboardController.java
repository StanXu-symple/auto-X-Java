package com.autox.poller.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.poller.service.DashboardService;
import com.autox.poller.vo.DashboardSummaryVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Auto-X 工作台仪表盘汇总数据控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public DashboardSummaryVO fetchSummary() {
        return dashboardService.getSummary();
    }
}
