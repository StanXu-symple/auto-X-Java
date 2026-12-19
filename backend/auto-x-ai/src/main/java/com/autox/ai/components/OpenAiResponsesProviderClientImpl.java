package com.autox.ai.components;

import com.autox.skill.enums.ReasoningEffortEnum;
import com.autox.common.components.JsonComponent;
import com.autox.common.constant.HeaderConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * OpenAI Responses / Chat Completions 双兼容协议客户端实现类
 *
 * 核心协议处理：
 * 1. 优先请求标准 /responses 接口；若目标兼容网关返回 404，自动无缝回退至 /chat/completions 接口；
 * 2. 流式对话阶段逐行解析上游 SSE data: 帧，同时兼容 response.reasoning_summary_text.delta、
 *    response.output_text.delta 以及 chat.completion.chunk 的 choices[0].delta.content；
 * 3. 返回结果自动剥离可能存在的外层 Markdown 代码围栏，并解析校验为标准 JSON Map。
 */
@Component
public class OpenAiResponsesProviderClientImpl implements AiModelProviderClient {

    private final JsonComponent jsonComponent;
    private final HttpClient httpClient;

    public OpenAiResponsesProviderClientImpl(JsonComponent jsonComponent) {
        this.jsonComponent = jsonComponent;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public List<String> listAvailableModels(String baseUrl, String plainApiKey, int timeoutSeconds) {
        String normalizedBase = normalizeBaseUrl(baseUrl);
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(normalizedBase + "/models"))
                    .header(HeaderConstants.AUTHORIZATION, HeaderConstants.BEARER_PREFIX + plainApiKey.trim())
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(Math.max(10, timeoutSeconds)))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                throw new BusinessException(ErrorCodeEnum.UNAUTHORIZED, "AI 数据源 API Key 校验失败（HTTP " + response.statusCode() + "）");
            }
            if (response.statusCode() != 200) {
                throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "拉取模型列表失败: HTTP " + response.statusCode());
            }
            JsonNode root = jsonComponent.getObjectMapper().readTree(response.body());
            List<String> models = new ArrayList<>();
            if (root != null && root.has("data") && root.get("data").isArray()) {
                for (JsonNode item : root.get("data")) {
                    if (item.path("id").isTextual() && !item.get("id").asText().isBlank()) {
                        models.add(item.get("id").asText().trim());
                    }
                }
            }
            if (models.isEmpty()) {
                throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "网关未返回可用模型，请核对地址或手动填写模型 ID");
            }
            return models.stream().distinct().sorted().toList();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "无法读取模型列表，请检查网关地址及响应格式");
        }
    }

    @Override
    public ModelJsonCompletionResult generateJsonObject(ModelCompletionRequest req) {
        String normalizedBase = normalizeBaseUrl(req.getBaseUrl());
        Duration timeout = Duration.ofSeconds(Math.max(15, req.getTimeoutSeconds()));

        Map<String, Object> responsesPayload = new LinkedHashMap<>();
        responsesPayload.put("model", req.getModel());
        responsesPayload.put("instructions", req.getSystemInstructions());
        responsesPayload.put("input", req.getUserInput());
        responsesPayload.put("max_output_tokens", req.getMaxOutputTokens());
        applyEffort(responsesPayload, req, false);

        try {
            HttpResponse<String> resp = postJson(
                    normalizedBase + "/responses", req.getPlainApiKey(), jsonComponent.toJson(responsesPayload), timeout
            );
            if (resp.statusCode() == 404) {
                return callChatCompletionsFallback(normalizedBase, req, timeout);
            }
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR,
                        "模型生成失败（HTTP " + resp.statusCode() + "）: " + truncate(resp.body(), 300));
            }
            JsonNode root = jsonComponent.fromJson(resp.body(), JsonNode.class);
            String outputText = extractResponsesOutputText(root);
            JsonNode usage = root != null ? root.path("usage") : null;
            int inTokens = usage != null ? usage.path("input_tokens").asInt(0) : 0;
            int outTokens = usage != null ? usage.path("output_tokens").asInt(0) : 0;
            return buildValidatedJsonResult(outputText, inTokens, outTokens);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "请求 AI 模型服务异常: " + ex.getMessage());
        }
    }

    @Override
    public ModelJsonCompletionResult streamJsonObject(ModelCompletionRequest req, Consumer<StreamDeltaChunk> onDelta) {
        String normalizedBase = normalizeBaseUrl(req.getBaseUrl());
        Duration timeout = Duration.ofSeconds(Math.max(20, req.getTimeoutSeconds()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", req.getModel());
        payload.put("instructions", req.getSystemInstructions());
        payload.put("input", req.getUserInput());
        payload.put("max_output_tokens", req.getMaxOutputTokens());
        payload.put("stream", true);
        applyEffort(payload, req, false);

        try {
            HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(normalizedBase + "/responses"))
                    .header(HeaderConstants.AUTHORIZATION, HeaderConstants.BEARER_PREFIX + req.getPlainApiKey().trim())
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .timeout(timeout)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonComponent.toJson(payload), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<InputStream> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() == 404) {
                ModelJsonCompletionResult fallback = callChatCompletionsFallback(normalizedBase, req, timeout);
                if (onDelta != null && fallback.getRawText() != null) {
                    onDelta.accept(new StreamDeltaChunk("output", fallback.getRawText()));
                }
                return fallback;
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String errBody = new String(response.body().readAllBytes(), StandardCharsets.UTF_8);
                throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR,
                        "流式模型调用失败（HTTP " + response.statusCode() + "）: " + truncate(errBody, 300));
            }

            StringBuilder fullOutput = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (!trimmed.startsWith("data:")) {
                        continue;
                    }
                    String dataPart = trimmed.substring(5).trim();
                    if (dataPart.isEmpty() || "[DONE]".equals(dataPart)) {
                        continue;
                    }
                    JsonNode evt = jsonComponent.fromJson(dataPart, JsonNode.class);
                    if (evt == null) {
                        continue;
                    }
                    String evtType = evt.path("type").asText("");
                    if ("response.reasoning_summary_text.delta".equals(evtType)) {
                        String delta = evt.path("delta").asText("");
                        if (!delta.isEmpty() && onDelta != null) {
                            onDelta.accept(new StreamDeltaChunk("reasoning", delta));
                        }
                    } else if ("response.output_text.delta".equals(evtType)) {
                        String delta = evt.path("delta").asText("");
                        if (!delta.isEmpty()) {
                            fullOutput.append(delta);
                            if (onDelta != null) {
                                onDelta.accept(new StreamDeltaChunk("output", delta));
                            }
                        }
                    } else if ("response.completed".equals(evtType) && fullOutput.isEmpty()) {
                        String completedText = extractResponsesOutputText(evt.path("response"));
                        fullOutput.append(completedText);
                    }
                }
            }
            return buildValidatedJsonResult(fullOutput.toString(), 0, 0);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "流式读取 AI 模型响应异常: " + ex.getMessage());
        }
    }

    private ModelJsonCompletionResult callChatCompletionsFallback(String normalizedBase,
                                                                  ModelCompletionRequest req,
                                                                  Duration timeout) throws Exception {
        Map<String, Object> chatPayload = new LinkedHashMap<>(Map.of(
                "model", req.getModel(),
                "messages", List.of(
                        Map.of("role", "system", "content", req.getSystemInstructions()),
                        Map.of("role", "user", "content", req.getUserInput())
                ),
                "max_tokens", req.getMaxOutputTokens(),
                "response_format", Map.of("type", "json_object")
        ));
        applyEffort(chatPayload, req, true);
        HttpResponse<String> resp = postJson(
                normalizedBase + "/chat/completions", req.getPlainApiKey(), jsonComponent.toJson(chatPayload), timeout
        );
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR,
                    "模型兼容接口调用失败（HTTP " + resp.statusCode() + "）: " + truncate(resp.body(), 300));
        }
        JsonNode root = jsonComponent.fromJson(resp.body(), JsonNode.class);
        String content = "";
        if (root != null && root.path("choices").isArray() && !root.path("choices").isEmpty()) {
            content = root.path("choices").get(0).path("message").path("content").asText("");
        }
        JsonNode usage = root != null ? root.path("usage") : null;
        int inTokens = usage != null ? usage.path("prompt_tokens").asInt(0) : 0;
        int outTokens = usage != null ? usage.path("completion_tokens").asInt(0) : 0;
        return buildValidatedJsonResult(content, inTokens, outTokens);
    }

    private HttpResponse<String> postJson(String url, String apiKey, String body, Duration timeout) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header(HeaderConstants.AUTHORIZATION, HeaderConstants.BEARER_PREFIX + apiKey.trim())
                .header("Content-Type", "application/json")
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String extractResponsesOutputText(JsonNode root) {
        if (root == null) {
            return "";
        }
        if (root.hasNonNull("output_text")) {
            return root.get("output_text").asText();
        }
        StringBuilder sb = new StringBuilder();
        JsonNode outputArr = root.path("output");
        if (outputArr.isArray()) {
            for (JsonNode item : outputArr) {
                JsonNode contentArr = item.path("content");
                if (contentArr.isArray()) {
                    for (JsonNode part : contentArr) {
                        if (part.hasNonNull("text")) {
                            sb.append(part.get("text").asText());
                        }
                    }
                }
            }
        }
        return sb.toString();
    }

    private ModelJsonCompletionResult buildValidatedJsonResult(String rawText, int inTokens, int outTokens) {
        String cleaned = stripCodeFences(rawText);
        if (cleaned.isEmpty()) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "模型返回内容为空");
        }
        Map<String, Object> parsed = jsonComponent.fromJson(cleaned, new TypeReference<Map<String, Object>>() {
        });
        if (parsed == null) {
            throw new BusinessException(ErrorCodeEnum.UPSTREAM_ERROR, "模型未返回合法的 JSON 结构");
        }
        return ModelJsonCompletionResult.builder()
                .rawText(cleaned)
                .parsedJson(parsed)
                .inputTokens(inTokens)
                .outputTokens(outTokens)
                .build();
    }

    private String stripCodeFences(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1).trim();
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3).trim();
            }
        }
        return trimmed;
    }

    /** 两种协议共用强度选择，默认档不下发参数以兼容不支持推理的模型。 */
    private void applyEffort(Map<String, Object> payload, ModelCompletionRequest request, boolean chat) {
        String code = request.getReasoningEffort();
        if (code == null || code.isBlank() || ReasoningEffortEnum.DEFAULT.getCode().equals(code)) return;
        if (chat) payload.put("reasoning_effort", code);
        else payload.put("reasoning", Map.of("effort", code));
    }

    private String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "AI 数据源 Base URL 不能为空");
        }
        return baseUrl.trim().replaceAll("/+$", "");
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
