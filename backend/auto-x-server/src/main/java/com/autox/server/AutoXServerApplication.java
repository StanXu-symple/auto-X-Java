package com.autox.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Auto-X 主后端聚合服务启动入口
 * 聚合原认证中心、管理后台、X 轮询、Skills 管理、AI 创作与智能体编排、QQ 推送模块为单一进程，
 * 通过 Nacos 3 注册发现与 OpenFeign 协同独立运行的 auto-x-xhs-worker 浏览器执行服务
 */
@SpringBootApplication(scanBasePackages = {
        "com.autox.common",
        "com.autox.api",
        "com.autox.auth",
        "com.autox.poller",
        "com.autox.qq",
        "com.autox.skill",
        "com.autox.ai",
        "com.autox.server"
})
@EnableDiscoveryClient
@EnableFeignClients(basePackages = "com.autox.api.feign")
@EnableScheduling
@MapperScan(basePackages = {
        "com.autox.auth.mapper",
        "com.autox.poller.mapper",
        "com.autox.qq.mapper",
        "com.autox.skill.mapper",
        "com.autox.ai.mapper"
})
public class AutoXServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AutoXServerApplication.class, args);
    }
}
