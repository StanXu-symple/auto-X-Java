package com.autox.skill.service;

import com.autox.common.vo.PaginatedVO;
import com.autox.skill.dto.SkillRequestsDTO;
import com.autox.skill.entity.AiFeatureEntity;
import com.autox.skill.entity.AiSettingEntity;
import com.autox.skill.entity.AiSkillEntity;
import com.autox.skill.vo.SkillResponsesVO;

import java.util.List;
import java.util.Map;

/**
 * AI 创作设置、功能点与提示词/Skills 服务接口（面向接口编程）
 */
public interface AiSkillService {

    /**
     * 启动时幂等初始化默认 AI 设置、内置功能点及 3 条默认提示词
     */
    void ensureDefaultSkillsAndSettingsSeeded();

    SkillResponsesVO.AiSettingsVO getAiSettings();

    AiSettingEntity getAiSettingEntity();

    SkillResponsesVO.AiSettingsVO updateAiSettings(SkillRequestsDTO.AiSettingUpdateDTO request);

    List<Map<String, Object>> listActiveFeatures();

    AiFeatureEntity getFeatureByCodeOrDefault(String code);

    PaginatedVO<SkillResponsesVO.AiSkillVO> listSkills(int page, int pageSize, Boolean active, String contentType);

    /**
     * 按管理员指定的 ID 顺序解析并校验全部启用的提示词或 Skills（供 AI 草稿生成、对话与 Agent 节点冻结快照调用）
     */
    List<AiSkillEntity> resolveActiveSkillsInOrder(List<Integer> orderedSkillIds);

    SkillResponsesVO.AiSkillVO createCustomSkill(SkillRequestsDTO.SkillCreateDTO request);

    SkillResponsesVO.AiSkillVO updateSkill(Integer id, SkillRequestsDTO.SkillUpdateDTO request);

    void deleteSkill(Integer id);

    SkillResponsesVO.GithubSkillImportResultVO importGithubSkills(SkillRequestsDTO.GithubSkillImportDTO request);

    SkillResponsesVO.GithubSkillImportResultVO updateGithubSkill(Integer skillId);

    SkillResponsesVO.AiSkillVO toSkillVO(AiSkillEntity entity);
}
