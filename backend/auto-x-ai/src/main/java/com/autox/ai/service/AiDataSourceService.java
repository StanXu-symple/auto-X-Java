package com.autox.ai.service;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.vo.AiResponsesVO;

import java.util.List;

/**
 * 统一 AI 数据源加密凭据与连通校验服务接口（面向接口编程）
 */
public interface AiDataSourceService {

    AiResponsesVO.AiDataSourceStatusVO getDataSourceStatus();

    AiResponsesVO.AiDataSourceStatusVO saveDataSource(AiRequestsDTO.AiDataSourceSaveDTO request);

    AiResponsesVO.AiDataSourceTestVO testDataSource();

    List<String> listRemoteModels();

    /** 根据未保存的连接参数获取模型，不修改当前生效的数据源。 */
    List<String> discoverModels(AiRequestsDTO.ModelDiscoveryDTO request);

    void deleteDataSource();

    /**
     * 获取当前已就绪数据源及已解密 API Key（供各 AI 生成、智能体对话与流程编排组件使用）
     */
    ResolvedAiDataSource requireActiveDataSource();

    record ResolvedAiDataSource(String name, String protocol, String baseUrl, String model, String plainApiKey, int version) {
    }
}
