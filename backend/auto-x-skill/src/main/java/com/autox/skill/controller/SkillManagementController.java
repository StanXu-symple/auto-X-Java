package com.autox.skill.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import com.autox.common.vo.PaginatedVO;
import com.autox.skill.dto.SkillRequestsDTO;
import com.autox.skill.service.AiSkillService;
import com.autox.skill.vo.SkillResponsesVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Auto-X AI 创作设置、功能点及提示词/GitHub Skills 管理控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/ai")
public class SkillManagementController {

    private final AiSkillService aiSkillService;

    public SkillManagementController(AiSkillService aiSkillService) {
        this.aiSkillService = aiSkillService;
    }

    @GetMapping("/settings")
    public SkillResponsesVO.AiSettingsVO querySettings() {
        return aiSkillService.getAiSettings();
    }

    @PatchMapping("/settings")
    public SkillResponsesVO.AiSettingsVO modifySettings(@RequestBody SkillRequestsDTO.AiSettingUpdateDTO body) {
        return aiSkillService.updateAiSettings(body);
    }

    @GetMapping("/features")
    public List<Map<String, Object>> queryFeatures() {
        return aiSkillService.listActiveFeatures();
    }

    @GetMapping("/skills")
    public PaginatedVO<SkillResponsesVO.AiSkillVO> querySkills(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "100") int pageSize,
            @RequestParam(name = "active", required = false) Boolean active,
            @RequestParam(name = "content_type", required = false) String contentType) {
        return aiSkillService.listSkills(page, pageSize, active, contentType);
    }

    @PostMapping("/skills")
    public SkillResponsesVO.AiSkillVO addCustomSkill(@Valid @RequestBody SkillRequestsDTO.SkillCreateDTO body) {
        return aiSkillService.createCustomSkill(body);
    }

    @PatchMapping("/skills/{id}")
    public SkillResponsesVO.AiSkillVO modifySkill(@PathVariable("id") Integer id,
                                                  @RequestBody SkillRequestsDTO.SkillUpdateDTO body) {
        return aiSkillService.updateSkill(id, body);
    }

    @DeleteMapping("/skills/{id}")
    public MessageVO removeSkill(@PathVariable("id") Integer id) {
        aiSkillService.deleteSkill(id);
        return MessageVO.of("提示词或 Skill 已删除");
    }

    @PostMapping("/skills/import-github")
    public SkillResponsesVO.GithubSkillImportResultVO importFromGithub(
            @Valid @RequestBody SkillRequestsDTO.GithubSkillImportDTO body) {
        return aiSkillService.importGithubSkills(body);
    }

    @PostMapping("/skills/{id}/update-github")
    public SkillResponsesVO.GithubSkillImportResultVO syncGithubSkill(@PathVariable("id") Integer id) {
        return aiSkillService.updateGithubSkill(id);
    }
}
