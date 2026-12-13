package com.autox.xhsworker;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 小红书与浏览器自动化独立执行器服务启动入口
 * <p>
 * 架构职责：
 * 1. 作为单独部署运行的 Spring Boot 微服务，独占 Playwright 持久化浏览器上下文池，与主后端服务解耦；
 * 2. 提供小红书管理员 Cookie 登录态注入、创作者中心图文自动发布、安全验证二维码实时截取与轮询能力；
 * 3. 提供无登录态隔离临时标签页的 X（Twitter）公开原帖 DOM 身份校验与高清 PNG 截图采集能力；
 * 4. 基于 PostgreSQL browser_job_results 持久化执行结果，并通过 Nacos + OpenFeign 可靠回调主后端完成对账。
 */
@SpringBootApplication(scanBasePackages = {
        "com.autox.common",
        "com.autox.api",
        "com.autox.xhsworker"
})
@EnableDiscoveryClient
@EnableScheduling
@EnableFeignClients(basePackages = "com.autox.api.feign")
@MapperScan("com.autox.xhsworker.mapper")
public class AutoXXhsWorkerApplication {

    /**
     * 独立执行器进程主函数入口
     *
     * @param args 命令行启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(AutoXXhsWorkerApplication.class, args);
    }
}
