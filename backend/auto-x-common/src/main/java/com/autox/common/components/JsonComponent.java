package com.autox.common.components;

import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 统一 JSON 序列化与反序列化组件
 * 复用全局 snake_case + UTC 配置的 ObjectMapper，消除业务层受检异常样板代码
 */
@Component
public class JsonComponent {

    private final ObjectMapper objectMapper;

    public JsonComponent(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "JSON 序列化失败: " + ex.getMessage());
        }
    }

    public <T> T fromJson(String json, Class<T> targetType) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, targetType);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "JSON 反序列化失败: " + ex.getMessage());
        }
    }

    public <T> T fromJson(String json, TypeReference<T> typeReference) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, typeReference);
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.INTERNAL_ERROR, "JSON 泛型反序列化失败: " + ex.getMessage());
        }
    }

    public Map<String, Object> toMapOrEmpty(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyMap();
        }
        Map<String, Object> parsed = fromJson(json, new TypeReference<Map<String, Object>>() {
        });
        return parsed != null ? parsed : Collections.emptyMap();
    }

    public List<String> toStringListOrEmpty(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        List<String> parsed = fromJson(json, new TypeReference<List<String>>() {
        });
        return parsed != null ? parsed : Collections.emptyList();
    }

    public List<Integer> toIntListOrEmpty(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        List<Integer> parsed = fromJson(json, new TypeReference<List<Integer>>() {
        });
        return parsed != null ? parsed : Collections.emptyList();
    }

    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }
}
