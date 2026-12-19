package com.autox.ai;

import com.autox.ai.components.AiModelProviderClient;
import com.autox.ai.components.OpenAiResponsesProviderClientImpl;
import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.entity.AiDataSourceEntity;
import com.autox.ai.mapper.AiDataSourceMapper;
import com.autox.ai.service.impl.AiDataSourceServiceImpl;
import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.skill.entity.AiSettingEntity;
import com.autox.skill.service.AiSkillService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 使用本地模拟网关核对凭据边界与实际发出的推理参数。 */
class AiDataSourceTest {
    private final ObjectMapper json = new ObjectMapper();
    private final AiDataSourceMapper mapper = mock(AiDataSourceMapper.class);
    private final AiSkillService skills = mock(AiSkillService.class);
    private final CredentialCipherComponent cipher = mock(CredentialCipherComponent.class);
    private final AiModelProviderClient client = new OpenAiResponsesProviderClientImpl(new JsonComponent(json));
    private final AiDataSourceServiceImpl service = new AiDataSourceServiceImpl(mapper, cipher, client, skills);
    private final ConcurrentHashMap<String, JsonNode> payloads = new ConcurrentHashMap<>();
    private HttpServer server;
    private String base;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void respond(String path, int status, String body) {
        server.createContext("/v1" + path, exchange -> {
            try (exchange) {
                if (!"Bearer test-key".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                payloads.put(path, json.readTree(exchange.getRequestBody().readAllBytes()));
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
    }

    private AiRequestsDTO.ModelDiscoveryDTO discovery(String key) {
        var request = new AiRequestsDTO.ModelDiscoveryDTO();
        request.setBaseUrl(base + "/");
        request.setApiKey(key);
        return request;
    }

    @Test
    void discoversWithoutSaving() {
        respond("/models", 200, """
                {"data":[{"id":"z"},{"id":"a"},{"id":"z "},{"id":""},{}]}
                """);
        var request = discovery("test-key");
        request.setBaseUrl(base.substring(0, base.length() - 3));
        assertEquals(List.of("a", "z"), service.discoverModels(request));
        verify(mapper, never()).upsertDataSource(any());
        verifyNoInteractions(cipher, skills);
    }

    @Test
    void onlyReusesSavedKeyForExactAddress() {
        var saved = new AiDataSourceEntity();
        saved.setBaseUrl(base);
        saved.setEncryptedApiKey("encrypted");
        when(mapper.selectById(anyInt())).thenReturn(saved);
        var request = discovery(null);
        request.setBaseUrl(base + "/another");
        assertThrows(BusinessException.class, () -> service.discoverModels(request));
        verifyNoInteractions(cipher);
        respond("/models", 200, "{\"data\":[{\"id\":\"example\"}]}");
        when(cipher.decrypt("encrypted")).thenReturn("test-key");
        assertEquals(List.of("example"), service.discoverModels(discovery(null)));
    }

    @Test
    void rejectedKeyDoesNotSignOutAdmin() {
        respond("/models", 200, "{}");
        var ex = assertThrows(BusinessException.class, () -> service.discoverModels(discovery("wrong-key")));
        assertEquals(ErrorCodeEnum.UPSTREAM_ERROR, ex.getErrorCode());
        assertFalse(ex.getMessage().contains("wrong-key"));
        assertThrows(BusinessException.class, () -> service.discoverModels(discovery("test-key")));
    }

    @Test
    void savesSharedEffortAndBindsKeyToAddress() {
        var saved = new AiDataSourceEntity();
        saved.setBaseUrl(base);
        saved.setEncryptedApiKey("encrypted");
        when(mapper.selectById(anyInt())).thenReturn(saved);
        var settings = new AiSettingEntity();
        settings.setReasoningEffort("high");
        when(skills.getAiSettingEntity()).thenReturn(settings);
        var request = new AiRequestsDTO.AiDataSourceSaveDTO();
        request.setName("测试");
        request.setBaseUrl(base + "/other");
        request.setModel("example");
        request.setReasoningEffort("high");
        assertThrows(BusinessException.class, () -> service.saveDataSource(request));
        request.setBaseUrl(base);
        assertEquals("high", service.saveDataSource(request).getReasoningEffort());
        verify(skills).updateAiSettings(argThat(update -> "high".equals(update.getReasoningEffort())));
        verify(mapper).upsertDataSource(argThat(value -> "encrypted".equals(value.getEncryptedApiKey())));
    }

    private AiModelProviderClient.ModelCompletionRequest completion(String effort) {
        return AiModelProviderClient.ModelCompletionRequest.builder().baseUrl(base).plainApiKey("test-key")
                .model("example").systemInstructions("测试").userInput("测试").reasoningEffort(effort).build();
    }

    @Test
    void responsesDefaultAndExplicitNone() {
        respond("/responses", 200, "{\"output_text\":\"{}\"}");
        client.generateJsonObject(completion("default"));
        assertFalse(payloads.get("/responses").has("reasoning"));
        client.generateJsonObject(completion("none"));
        assertEquals("none", payloads.get("/responses").at("/reasoning/effort").asText());
    }

    @Test
    void streamingAndFallbackHonorEffort() {
        respond("/responses", 404, "{}");
        respond("/chat/completions", 200, "{\"choices\":[{\"message\":{\"content\":\"{}\"}}]}");
        client.streamJsonObject(completion("high"), null);
        assertEquals("high", payloads.get("/responses").at("/reasoning/effort").asText());
        assertEquals("high", payloads.get("/chat/completions").path("reasoning_effort").asText());
    }
}
