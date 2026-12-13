package com.autox.skill.service;

import com.autox.common.vo.PaginatedVO;
import com.autox.skill.dto.SkillRequestsDTO;
import com.autox.skill.entity.AiListenTaskEntity;
import com.autox.skill.entity.AiListenTaskSubEntities;
import com.autox.skill.vo.SkillResponsesVO;

import java.util.List;

/**
 * AI 监听任务与历史回填配置管理服务接口（面向接口编程）
 */
public interface AiListenTaskService {

    SkillResponsesVO.ListenTaskPageVO listListenTasks(int page,
                                                      int pageSize,
                                                      String query,
                                                      String state,
                                                      Integer monitoredUserId,
                                                      Boolean includeArchived);

    SkillResponsesVO.ListenTaskVO getListenTaskDetail(Long id);

    AiListenTaskEntity getTaskEntityOrNull(Long id);

    /**
     * 查询所有当前处于启用状态（desired_state='enabled' 且无队列决策挂起）的监听任务
     */
    List<AiListenTaskEntity> listActiveEnabledTasks();

    List<Integer> listTaskSubscribedUserIds(Long taskId);

    List<Integer> listTaskOrderedSkillIds(Long taskId);

    SkillResponsesVO.ListenTaskVO createListenTask(Integer ownerAdminId, SkillRequestsDTO.ListenTaskSaveDTO request);

    SkillResponsesVO.ListenTaskVO updateListenTask(Long id, SkillRequestsDTO.ListenTaskSaveDTO request);

    SkillResponsesVO.ListenTaskVO pauseListenTask(Long id);

    SkillResponsesVO.ListenTaskVO resumeListenTask(Long id);

    SkillResponsesVO.ListenTaskVO archiveListenTask(Long id);

    SkillResponsesVO.ListenTaskVO applyQueueDecision(Long id, SkillRequestsDTO.QueueDecisionRequestDTO request);

    SkillResponsesVO.ListenTaskPreviewResultVO previewListenTask(SkillRequestsDTO.ListenTaskPreviewDTO request);

    SkillResponsesVO.BackfillVO createBackfill(Long taskId, SkillRequestsDTO.BackfillCreateDTO request);

    PaginatedVO<SkillResponsesVO.BackfillVO> listBackfills(Long taskId, int page, int pageSize);

    List<AiListenTaskSubEntities.BackfillEntity> listPendingBackfillEntities(int limit);

    void updateBackfillProgress(AiListenTaskSubEntities.BackfillEntity backfill);

    void recordTaskEvent(Long taskId, String eventType, String summary, Long jobId, Long backfillId);

    PaginatedVO<SkillResponsesVO.ListenTaskEventVO> listEvents(Long taskId, int page, int pageSize);
}
