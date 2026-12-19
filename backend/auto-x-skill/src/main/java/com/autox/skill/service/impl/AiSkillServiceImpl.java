package com.autox.skill.service.impl;

import com.autox.common.components.CredentialCipherComponent;
import com.autox.common.components.JsonComponent;
import com.autox.common.constant.CommonConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.enums.VerificationStatusEnum;
import com.autox.common.exception.BusinessException;
import com.autox.common.vo.PaginatedVO;
import com.autox.skill.components.GithubSkillFetcher;
import com.autox.skill.components.ListenTaskJobPort;
import com.autox.skill.constant.SkillConstants;
import com.autox.skill.dto.SkillRequestsDTO;
import com.autox.skill.entity.AiFeatureEntity;
import com.autox.skill.entity.AiSettingEntity;
import com.autox.skill.entity.AiSkillEntity;
import com.autox.skill.enums.ReasoningEffortEnum;
import com.autox.skill.enums.SkillEnums.SkillContentTypeEnum;
import com.autox.skill.enums.SkillEnums.SkillSourceTypeEnum;
import com.autox.skill.mapper.AiFeatureMapper;
import com.autox.skill.mapper.AiSettingMapper;
import com.autox.skill.mapper.AiSkillMapper;
import com.autox.skill.service.AiSkillService;
import com.autox.skill.vo.SkillResponsesVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * AI 创作设置、功能点与提示词/Skills 管理服务实现类
 */
@Service
public class AiSkillServiceImpl implements AiSkillService {

    private final AiSettingMapper settingMapper;
    private final AiFeatureMapper featureMapper;
    private final AiSkillMapper skillMapper;
    private final GithubSkillFetcher githubSkillFetcher;
    private final List<ListenTaskJobPort> jobPorts;
    private final CredentialCipherComponent cipherComponent;
    private final JsonComponent jsonComponent;

    public AiSkillServiceImpl(AiSettingMapper settingMapper,
                              AiFeatureMapper featureMapper,
                              AiSkillMapper skillMapper,
                              GithubSkillFetcher githubSkillFetcher,
                              List<ListenTaskJobPort> jobPorts,
                              CredentialCipherComponent cipherComponent,
                              JsonComponent jsonComponent) {
        this.settingMapper = settingMapper;
        this.featureMapper = featureMapper;
        this.skillMapper = skillMapper;
        this.githubSkillFetcher = githubSkillFetcher;
        this.jobPorts = jobPorts != null ? jobPorts : Collections.emptyList();
        this.cipherComponent = cipherComponent;
        this.jsonComponent = jsonComponent;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ensureDefaultSkillsAndSettingsSeeded() {
        Instant now = Instant.now();

        AiSettingEntity defaultSetting = new AiSettingEntity();
        defaultSetting.setId(CommonConstants.SINGLETON_CONFIG_ID);
        defaultSetting.setEnabled(Boolean.FALSE);
        defaultSetting.setAutoGenerate(Boolean.TRUE);
        defaultSetting.setProvider(SkillConstants.PROTOCOL_OPENAI_RESPONSES);
        defaultSetting.setModel(SkillConstants.DEFAULT_AI_MODEL);
        defaultSetting.setBaseUrl(SkillConstants.DEFAULT_OPENAI_BASE_URL);
        defaultSetting.setLanguage("zh-CN");
        defaultSetting.setTone("专业自然");
        defaultSetting.setReasoningEffort(ReasoningEffortEnum.MEDIUM.getCode());
        defaultSetting.setMaxAttempts(3);
        defaultSetting.setMaxOutputTokens(2500);
        defaultSetting.setRequestTimeoutSeconds(60);
        defaultSetting.setUpdatedAt(now);
        settingMapper.insertSettingIfAbsent(defaultSetting);

        AiFeatureEntity feature = new AiFeatureEntity();
        feature.setId((Integer) SkillConstants.BUILTIN_FEATURE.get("id"));
        feature.setCode((String) SkillConstants.BUILTIN_FEATURE.get("code"));
        feature.setName((String) SkillConstants.BUILTIN_FEATURE.get("name"));
        feature.setDescription((String) SkillConstants.BUILTIN_FEATURE.get("description"));
        feature.setBasePrompt((String) SkillConstants.BUILTIN_FEATURE.get("base_prompt"));
        feature.setIsActive(Boolean.TRUE);
        feature.setCreatedAt(now);
        feature.setUpdatedAt(now);
        featureMapper.insertFeatureIfAbsent(feature);

        for (Map<String, Object> item : SkillConstants.BUILTIN_SKILLS) {
            AiSkillEntity skill = new AiSkillEntity();
            skill.setId((Integer) item.get("id"));
            skill.setName((String) item.get("name"));
            skill.setDescription((String) item.get("description"));
            skill.setInstructions((String) item.get("instructions"));
            skill.setIsActive(Boolean.TRUE);
            skill.setVersion(1);
            skill.setSourceType(SkillSourceTypeEnum.CUSTOM.getCode());
            skill.setContentType(SkillContentTypeEnum.PROMPT.getCode());
            skill.setCreatedAt(now);
            skill.setUpdatedAt(now);
            skillMapper.insertBuiltinSkillIfAbsent(skill);
        }
    }

    @Override
    public AiSettingEntity getAiSettingEntity() {
        AiSettingEntity entity = settingMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID);
        if (entity == null) {
            ensureDefaultSkillsAndSettingsSeeded();
            entity = settingMapper.selectById(CommonConstants.SINGLETON_CONFIG_ID);
        }
        return entity;
    }

    @Override
    public SkillResponsesVO.AiSettingsVO getAiSettings() {
        AiSettingEntity entity = getAiSettingEntity();
        ListenTaskJobPort.AiDataSourceBrief ds = resolveDataSourceBrief();

        return SkillResponsesVO.AiSettingsVO.builder()
                .enabled(entity.getEnabled())
                .autoGenerate(entity.getAutoGenerate())
                .provider(entity.getProvider())
                .model(ds.configured() && ds.model() != null ? ds.model() : entity.getModel())
                .baseUrl(ds.configured() && ds.baseUrl() != null ? ds.baseUrl() : entity.getBaseUrl())
                .bridgeUrl(entity.getBridgeUrl())
                .providerReady(ds.ready())
                .keyConfigured(ds.configured())
                .keyStatus(ds.verificationStatus() != null ? ds.verificationStatus() : VerificationStatusEnum.UNVERIFIED.getCode())
                .workerStatus(CommonConstants.WORKER_STATUS_ONLINE)
                .workerLastHeartbeat(Instant.now())
                .promptTemplate(entity.getPromptTemplate())
                .language(entity.getLanguage())
                .tone(entity.getTone())
                .reasoningEffort(entity.getReasoningEffort())
                .maxAttempts(entity.getMaxAttempts())
                .maxOutputTokens(entity.getMaxOutputTokens())
                .requestTimeoutSeconds(entity.getRequestTimeoutSeconds())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.AiSettingsVO updateAiSettings(SkillRequestsDTO.AiSettingUpdateDTO request) {
        AiSettingEntity entity = getAiSettingEntity();
        if (request.getEnabled() != null) {
            entity.setEnabled(request.getEnabled());
        }
        if (request.getAutoGenerate() != null) {
            entity.setAutoGenerate(request.getAutoGenerate());
        }
        if (request.getPromptTemplate() != null) {
            entity.setPromptTemplate(request.getPromptTemplate());
        }
        if (request.getLanguage() != null && !request.getLanguage().isBlank()) {
            entity.setLanguage(request.getLanguage().trim());
        }
        if (request.getTone() != null && !request.getTone().isBlank()) {
            entity.setTone(request.getTone().trim());
        }
        if (request.getReasoningEffort() != null && !request.getReasoningEffort().isBlank()) {
            entity.setReasoningEffort(ReasoningEffortEnum.fromCode(request.getReasoningEffort().trim()).getCode());
        }
        if (request.getMaxAttempts() != null && request.getMaxAttempts() >= 1) {
            entity.setMaxAttempts(Math.min(request.getMaxAttempts(), 10));
        }
        if (request.getMaxOutputTokens() != null && request.getMaxOutputTokens() >= 256) {
            entity.setMaxOutputTokens(Math.min(request.getMaxOutputTokens(), 32000));
        }
        if (request.getRequestTimeoutSeconds() != null && request.getRequestTimeoutSeconds() >= 10) {
            entity.setRequestTimeoutSeconds(Math.min(request.getRequestTimeoutSeconds(), 600));
        }
        entity.setUpdatedAt(Instant.now());
        settingMapper.updateById(entity);
        return getAiSettings();
    }

    @Override
    public List<Map<String, Object>> listActiveFeatures() {
        List<AiFeatureEntity> features = featureMapper.selectList(new LambdaQueryWrapper<AiFeatureEntity>()
                .eq(AiFeatureEntity::getIsActive, Boolean.TRUE)
                .orderByAsc(AiFeatureEntity::getId));
        return features.stream().map(f -> Map.<String, Object>of(
                "id", f.getId(),
                "code", f.getCode(),
                "name", f.getName(),
                "description", f.getDescription() != null ? f.getDescription() : "",
                "is_active", Boolean.TRUE.equals(f.getIsActive())
        )).toList();
    }

    @Override
    public AiFeatureEntity getFeatureByCodeOrDefault(String code) {
        String targetCode = code != null && !code.isBlank() ? code.trim() : SkillConstants.DEFAULT_FEATURE_CODE;
        AiFeatureEntity feature = featureMapper.selectByCode(targetCode);
        if (feature == null) {
            ensureDefaultSkillsAndSettingsSeeded();
            feature = featureMapper.selectByCode(SkillConstants.DEFAULT_FEATURE_CODE);
        }
        return feature;
    }

    @Override
    public PaginatedVO<SkillResponsesVO.AiSkillVO> listSkills(int page, int pageSize, Boolean active, String contentType) {
        LambdaQueryWrapper<AiSkillEntity> wrapper = new LambdaQueryWrapper<>();
        if (active != null) {
            wrapper.eq(AiSkillEntity::getIsActive, active);
        }
        if (contentType != null && !contentType.isBlank()) {
            wrapper.eq(AiSkillEntity::getContentType, contentType.trim());
        }
        wrapper.orderByAsc(AiSkillEntity::getId);

        Page<AiSkillEntity> mpPage = skillMapper.selectPage(new Page<>(page, pageSize), wrapper);
        List<SkillResponsesVO.AiSkillVO> items = mpPage.getRecords().stream().map(this::toSkillVO).toList();
        return PaginatedVO.of(items, mpPage.getTotal(), page, pageSize);
    }

    @Override
    public List<AiSkillEntity> resolveActiveSkillsInOrder(List<Integer> orderedSkillIds) {
        if (orderedSkillIds == null || orderedSkillIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<Integer> distinctIds = orderedSkillIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.size() > 20) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "单次关联的提示词与 Skills 数量不能超过 20 项");
        }
        List<AiSkillEntity> dbSkills = skillMapper.selectBatchIds(distinctIds);
        Map<Integer, AiSkillEntity> byId = new HashMap<>();
        for (AiSkillEntity s : dbSkills) {
            byId.put(s.getId(), s);
        }

        List<AiSkillEntity> ordered = new ArrayList<>();
        int totalChars = 0;
        for (Integer id : distinctIds) {
            AiSkillEntity entity = byId.get(id);
            if (entity == null) {
                throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "所选提示词或 Skill 不存在: id=" + id);
            }
            if (!Boolean.TRUE.equals(entity.getIsActive())) {
                throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "所选提示词或 Skill 已停用: " + entity.getName());
            }
            totalChars += entity.getInstructions() != null ? entity.getInstructions().length() : 0;
            if (totalChars > 160_000) {
                throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "关联的指令总字符数超出 160,000 上限");
            }
            ordered.add(entity);
        }
        return ordered;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.AiSkillVO createCustomSkill(SkillRequestsDTO.SkillCreateDTO request) {
        String cleanName = request.getName().trim();
        if (skillMapper.selectByName(cleanName) != null) {
            throw new BusinessException(ErrorCodeEnum.CONFLICT, "同名提示词或 Skill 已存在: " + cleanName);
        }
        Instant now = Instant.now();
        AiSkillEntity entity = new AiSkillEntity();
        entity.setName(cleanName);
        entity.setDescription(request.getDescription());
        entity.setInstructions(request.getInstructions().trim());
        entity.setIsActive(request.getIsActive() == null || request.getIsActive());
        entity.setVersion(1);
        entity.setSourceType(SkillSourceTypeEnum.CUSTOM.getCode());
        entity.setContentType(SkillContentTypeEnum.PROMPT.getCode());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        skillMapper.insertSkillWithJson(entity);
        return toSkillVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.AiSkillVO updateSkill(Integer id, SkillRequestsDTO.SkillUpdateDTO request) {
        AiSkillEntity entity = getRequiredSkill(id);
        boolean isGithub = SkillSourceTypeEnum.GITHUB.getCode().equalsIgnoreCase(entity.getSourceType());

        if (!isGithub) {
            boolean contentChanged = false;
            if (request.getName() != null && !request.getName().isBlank()
                    && !request.getName().trim().equals(entity.getName())) {
                String newName = request.getName().trim();
                if (skillMapper.selectByName(newName) != null) {
                    throw new BusinessException(ErrorCodeEnum.CONFLICT, "名称已被占用: " + newName);
                }
                entity.setName(newName);
                contentChanged = true;
            }
            if (request.getDescription() != null) {
                entity.setDescription(request.getDescription());
                contentChanged = true;
            }
            if (request.getInstructions() != null && !request.getInstructions().isBlank()) {
                entity.setInstructions(request.getInstructions().trim());
                contentChanged = true;
            }
            if (contentChanged) {
                entity.setVersion((entity.getVersion() == null ? 1 : entity.getVersion()) + 1);
            }
        }
        if (request.getIsActive() != null) {
            entity.setIsActive(request.getIsActive());
        }
        entity.setUpdatedAt(Instant.now());
        skillMapper.updateSkillWithJson(entity);
        return toSkillVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSkill(Integer id) {
        skillMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.GithubSkillImportResultVO importGithubSkills(SkillRequestsDTO.GithubSkillImportDTO request) {
        GithubSkillFetcher.FetchedRepoSkills fetched = githubSkillFetcher.fetchSkillsFromGithub(
                request.getUrl(), request.getRef(), request.getPath()
        );
        return applyGithubBundles(fetched);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SkillResponsesVO.GithubSkillImportResultVO updateGithubSkill(Integer skillId) {
        AiSkillEntity entity = getRequiredSkill(skillId);
        if (!SkillSourceTypeEnum.GITHUB.getCode().equalsIgnoreCase(entity.getSourceType())) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "仅 GitHub 导入的 Skill 支持远程同步更新");
        }
        Map<String, Object> meta = jsonComponent.toMapOrEmpty(entity.getSourceMetadata());
        String repo = String.valueOf(meta.getOrDefault("repository", ""));
        String ref = String.valueOf(meta.getOrDefault("ref", "main"));
        String path = String.valueOf(meta.getOrDefault("path", ""));
        if (repo.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "该 Skill 缺少有效的 GitHub 来源元数据");
        }
        GithubSkillFetcher.FetchedRepoSkills fetched = githubSkillFetcher.fetchSkillsFromGithub(
                "https://github.com/" + repo, ref, path
        );
        return applyGithubBundles(fetched);
    }

    @Override
    public SkillResponsesVO.AiSkillVO toSkillVO(AiSkillEntity e) {
        return SkillResponsesVO.AiSkillVO.builder()
                .id(e.getId())
                .name(e.getName())
                .description(e.getDescription())
                .instructions(e.getInstructions())
                .outputSchema(e.getOutputSchema() != null ? jsonComponent.fromJson(e.getOutputSchema(), Object.class) : null)
                .isActive(e.getIsActive())
                .version(e.getVersion())
                .sourceType(e.getSourceType())
                .contentType(e.getContentType())
                .sourceMetadata(e.getSourceMetadata() != null ? jsonComponent.toMapOrEmpty(e.getSourceMetadata()) : null)
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    private SkillResponsesVO.GithubSkillImportResultVO applyGithubBundles(GithubSkillFetcher.FetchedRepoSkills fetched) {
        Instant now = Instant.now();
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        List<SkillResponsesVO.AiSkillVO> affectedSkills = new ArrayList<>();

        for (GithubSkillFetcher.ParsedSkillBundle bundle : fetched.getBundles()) {
            String sourceKey = cipherComponent.sha256Hex("github:" + fetched.getRepository() + ":" + bundle.getRelativeSkillMdPath());
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("repository", fetched.getRepository());
            metadata.put("download_method", "codeload_zip");
            metadata.put("ref", fetched.getResolvedRef());
            metadata.put("commit", fetched.getCommitSha());
            metadata.put("path", bundle.getRelativeSkillMdPath());
            metadata.put("import_path", fetched.getImportPath());
            metadata.put("url", bundle.getWebUrl());
            metadata.put("bundle_id", bundle.getBundleId());
            metadata.put("prompt_file", SkillConstants.SKILL_MARKDOWN_FILENAME);
            metadata.put("prompt_sha256", bundle.getPromptSha256());
            metadata.put("file_count", bundle.getFileCount());
            metadata.put("reference_files", bundle.getReferenceFiles());
            metadata.put("warnings", Collections.emptyList());

            AiSkillEntity existing = skillMapper.selectBySourceKey(sourceKey);
            if (existing == null) {
                String uniqueName = ensureUniqueSkillName(bundle.getName(), fetched.getRepository());
                AiSkillEntity entity = new AiSkillEntity();
                entity.setName(uniqueName);
                entity.setDescription(bundle.getDescription());
                entity.setInstructions(bundle.getCompiledInstructions());
                entity.setIsActive(Boolean.TRUE);
                entity.setVersion(1);
                entity.setRemoteSkillId(fetched.getRepository() + ":" + bundle.getRelativeSkillMdPath());
                entity.setRemoteSkillVersion(fetched.getCommitSha());
                entity.setSourceType(SkillSourceTypeEnum.GITHUB.getCode());
                entity.setContentType(SkillContentTypeEnum.SKILL.getCode());
                entity.setSourceKey(sourceKey);
                entity.setSourceMetadata(jsonComponent.toJson(metadata));
                entity.setCreatedAt(now);
                entity.setUpdatedAt(now);
                skillMapper.insertSkillWithJson(entity);
                created++;
                affectedSkills.add(toSkillVO(entity));
            } else {
                boolean sameCommitAndContent = fetched.getCommitSha().equals(existing.getRemoteSkillVersion())
                        && bundle.getCompiledInstructions().equals(existing.getInstructions());
                if (sameCommitAndContent) {
                    unchanged++;
                    affectedSkills.add(toSkillVO(existing));
                } else {
                    existing.setDescription(bundle.getDescription());
                    existing.setInstructions(bundle.getCompiledInstructions());
                    existing.setVersion((existing.getVersion() == null ? 1 : existing.getVersion()) + 1);
                    existing.setRemoteSkillVersion(fetched.getCommitSha());
                    existing.setSourceMetadata(jsonComponent.toJson(metadata));
                    existing.setUpdatedAt(now);
                    skillMapper.updateSkillWithJson(existing);
                    updated++;
                    affectedSkills.add(toSkillVO(existing));
                }
            }
        }

        return SkillResponsesVO.GithubSkillImportResultVO.builder()
                .repository(fetched.getRepository())
                .commit(fetched.getCommitSha())
                .created(created)
                .updated(updated)
                .unchanged(unchanged)
                .skills(affectedSkills)
                .warnings(fetched.getWarnings())
                .build();
    }

    private String ensureUniqueSkillName(String desiredName, String repo) {
        if (skillMapper.selectByName(desiredName) == null) {
            return desiredName;
        }
        String withRepo = desiredName + " (" + repo + ")";
        if (withRepo.length() > 98) {
            withRepo = withRepo.substring(0, 98);
        }
        if (skillMapper.selectByName(withRepo) == null) {
            return withRepo;
        }
        return desiredName.substring(0, Math.min(desiredName.length(), 85)) + "-" + (System.currentTimeMillis() % 10000);
    }

    private AiSkillEntity getRequiredSkill(Integer id) {
        AiSkillEntity entity = skillMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCodeEnum.NOT_FOUND, "未找到指定的提示词或 Skill: id=" + id);
        }
        return entity;
    }

    private ListenTaskJobPort.AiDataSourceBrief resolveDataSourceBrief() {
        if (jobPorts.isEmpty()) {
            return new ListenTaskJobPort.AiDataSourceBrief(false, false, null, null, null, null);
        }
        return jobPorts.get(0).getAiDataSourceBrief();
    }
}
