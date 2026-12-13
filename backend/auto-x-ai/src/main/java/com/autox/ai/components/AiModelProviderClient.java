package com.autox.ai.components;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 统一 AI 模型服务客户端接口（面向接口编程）
 * 支持 OpenAI Responses 协议（自动向下兼容 OpenAI Chat Completions 接口网关），提供模型拉取、结构化生成及流式增量输出能力
 */
public interface AiModelProviderClient {

    /**
     * 拉取目标网关支持的模型列表（同时用于连通测试）
     */
    List<String> listAvailableModels(String baseUrl, String plainApiKey, int timeoutSeconds);

    /**
     * 执行结构化 JSON 生成请求（用于草稿创作、提示词自动生成及 Agent 编排节点）
     */
    ModelJsonCompletionResult generateJsonObject(ModelCompletionRequest request);

    /**
     * 执行支持增量回调的流式 JSON 生成请求（用于智能体多轮流式对话 SSE 实时预览）
     */
    ModelJsonCompletionResult streamJsonObject(ModelCompletionRequest request, Consumer<StreamDeltaChunk> onDelta);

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

    record StreamDeltaChunk(String type, String delta) {
    }
}
