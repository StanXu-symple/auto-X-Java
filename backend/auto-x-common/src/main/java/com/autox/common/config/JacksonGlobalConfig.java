package com.autox.common.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.TimeZone;

/**
 * 全局 Jackson 序列化配置类
 * 统一启用 snake_case 命名策略与 UTC ISO-8601 时间格式，与 Vue 3 前端契约保持 100% 兼容
 */
@Configuration
@EnableConfigurationProperties(AutoXSecurityProperties.class)
public class JacksonGlobalConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer autoXJacksonCustomizer() {
        return builder -> {
            builder.propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
            builder.timeZone(TimeZone.getTimeZone("UTC"));
            builder.modules(new JavaTimeModule());
            builder.featuresToDisable(
                    SerializationFeature.WRITE_DATES_AS_TIMESTAMPS,
                    DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES
            );
        };
    }

    /**
     * 构建独立可复用的标准 ObjectMapper 工具实例
     */
    public static ObjectMapper createSnakeCaseUtcMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        mapper.setTimeZone(TimeZone.getTimeZone("UTC"));
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return mapper;
    }
}
