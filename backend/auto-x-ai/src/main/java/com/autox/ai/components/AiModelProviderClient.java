package com.autox.ai.components;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 统一 AI 模型服务客户端接口（面向接口编程）
 * 支持 OpenAI Responses 协议（自动向下兼容 OpenAI Chat Completions 接口网关），提供模型拉取与结构化生成能力
 */
public interface AiModelProviderClient {

    /**
     * 拉取目标网关支持的模型列表（同时用于连通测试）
     */
    List<String> listAvailableModels(String baseUrl, String plainApiKey, int timeoutSeconds);

    /**
     * 执行结构化 JSON 生成请求（用于草稿创作与提示词自动生成）
     */
    ModelJsonCompletionResult generateJsonObject(ModelCompletionRequest request);

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class ModelCompletionRequest {
        private String baseUrl;
        private String plainApiKey;
        private String model;
        private String systemInstructions;
        private String userInput;
        private String reasoningEffort;
        private int maxOutputTokens;
        private int timeoutSeconds;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class ModelJsonCompletionResult {
        private String rawText;
        private Map<String, Object> parsedJson;
        private int inputTokens;
        private int outputTokens;
    }
}
