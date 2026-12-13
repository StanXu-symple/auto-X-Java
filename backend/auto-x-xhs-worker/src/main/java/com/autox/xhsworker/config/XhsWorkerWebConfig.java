package com.autox.xhsworker.config;

import com.autox.xhsworker.constant.XhsWorkerConstants;
import com.autox.xhsworker.interceptor.XhsInternalTokenInterceptor;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 小红书独立执行器 Web MVC 与后台任务线程池配置类
 */
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(XhsWorkerProperties.class)
public class XhsWorkerWebConfig implements WebMvcConfigurer {

    private final XhsInternalTokenInterceptor internalTokenInterceptor;
    private final XhsWorkerProperties workerProperties;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(internalTokenInterceptor)
                .addPathPatterns(
                        XhsWorkerConstants.INTERCEPT_V1_PATTERN,
                        XhsWorkerConstants.INTERCEPT_API_PATTERN
                );
    }

    /**
     * 配置后台浏览器任务调度执行线程池（自动透传 SLF4J MDC TraceId 上下文）
     *
     * @return 任务执行器
     */
    @Bean(name = XhsWorkerConstants.JOB_EXECUTOR_BEAN_NAME)
    public ThreadPoolTaskExecutor xhsJobTaskExecutor() {
        int concurrency = workerProperties.normalizedMaxConcurrency();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(2, concurrency + 1));
        executor.setMaxPoolSize(Math.max(4, concurrency * 2 + 2));
        executor.setQueueCapacity(64);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix(XhsWorkerConstants.JOB_THREAD_NAME_PREFIX);
        executor.setTaskDecorator(mdcPropagatingTaskDecorator());
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    /**
     * 构建跨异步线程复制并自动清理 MDC 链路上下文的装饰器
     */
    private TaskDecorator mdcPropagatingTaskDecorator() {
        return runnable -> {
            Map<String, String> contextMap = MDC.getCopyOfContextMap();
            return () -> {
                if (contextMap != null) {
                    MDC.setContextMap(contextMap);
                }
                try {
                    runnable.run();
                } finally {
                    MDC.clear();
                }
            };
        };
    }
}
