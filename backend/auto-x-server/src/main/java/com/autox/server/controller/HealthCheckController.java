package com.autox.server.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

/**
 * 主后端服务存活与 PostgreSQL 数据库就绪探针控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/health")
public class HealthCheckController {

    private final JdbcTemplate jdbcTemplate;

    public HealthCheckController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/live")
    public Map<String, Object> liveness() {
        return Map.of("status", "ok", "timestamp", Instant.now());
    }

    @GetMapping("/ready")
    public Map<String, Object> readiness() {
        try {
            Integer probe = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            if (probe == null || probe != 1) {
                throw new IllegalStateException("PostgreSQL 探针返回异常");
            }
            return Map.of("status", "ready", "database", "postgresql", "timestamp", Instant.now());
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.SERVICE_UNAVAILABLE, "PostgreSQL 数据库尚未就绪: " + ex.getMessage());
        }
    }
}
