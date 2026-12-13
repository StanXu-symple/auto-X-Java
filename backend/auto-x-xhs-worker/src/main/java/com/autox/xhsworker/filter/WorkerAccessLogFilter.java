package com.autox.xhsworker.filter;

import com.autox.common.constant.HeaderConstants;
import com.autox.xhsworker.constant.XhsWorkerConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 独立执行器内部请求访问日志过滤器
 * <p>
 * 在 {@link com.autox.common.filter.RequestTraceFilter} 注入链路 TraceId 之后运行，
 * 记录每次内部任务调用的请求方法、路径、调用方服务标识、响应状态码及耗时，不记录请求体与敏感头。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class WorkerAccessLogFilter extends OncePerRequestFilter {

    private static final String LIVE_HEALTH_URI =
            XhsWorkerConstants.HEALTH_BASE_PATH + XhsWorkerConstants.HEALTH_LIVE_SUB_PATH;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long startNanos = System.nanoTime();
        String uri = request.getRequestURI();
        String method = request.getMethod();
        String caller = request.getHeader(HeaderConstants.X_INTERNAL_CALLER);
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            int status = response.getStatus();
            boolean isHealthyLiveProbe = LIVE_HEALTH_URI.equals(uri) && status < 400;
            if (!isHealthyLiveProbe) {
                log.info("xhs-worker 请求完成: method={}, uri={}, caller={}, status={}, durationMs={}",
                        method, uri, caller != null ? caller : "-", status, durationMs);
            }
        }
    }
}
