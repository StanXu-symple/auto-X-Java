package com.autox.ai.controller;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.service.AiDataSourceService;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Auto-X 统一 AI 数据源配置与模型连通测试控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/ai-data-source")
public class AiDataSourceController {

    private final AiDataSourceService dataSourceService;

    public AiDataSourceController(AiDataSourceService dataSourceService) {
        this.dataSourceService = dataSourceService;
    }

    @GetMapping
    public AiResponsesVO.AiDataSourceStatusVO queryStatus() {
        return dataSourceService.getDataSourceStatus();
    }

    @PutMapping
    public AiResponsesVO.AiDataSourceStatusVO saveConfig(@Valid @RequestBody AiRequestsDTO.AiDataSourceSaveDTO body) {
        return dataSourceService.saveDataSource(body);
    }

    @PostMapping("/test")
    public AiResponsesVO.AiDataSourceTestVO verifyConnection() {
        return dataSourceService.testDataSource();
    }

    @GetMapping("/models")
    public Map<String, Object> queryModels() {
        return Map.of("models", dataSourceService.listRemoteModels());
    }

    @PostMapping("/models")
    public Map<String, Object> discoverModels(@Valid @RequestBody AiRequestsDTO.ModelDiscoveryDTO body) {
        return Map.of("models", dataSourceService.discoverModels(body));
    }

    @DeleteMapping
    public MessageVO removeConfig() {
        dataSourceService.deleteDataSource();
        return MessageVO.of("AI 数据源已删除");
    }
}
