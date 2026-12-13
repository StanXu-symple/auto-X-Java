package com.autox.skill.mapper;

import com.autox.skill.entity.AiListenTaskEntity;
import com.autox.skill.entity.AiListenTaskSubEntities;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * AI 监听任务及订阅、关联 Skill、历史回填、事件 Mapper 接口（SQL 位于 resources/mapper/skill/AiListenTaskMapper.xml）
 */
@Mapper
public interface AiListenTaskMapper extends BaseMapper<AiListenTaskEntity> {

    int insertTaskWithJson(AiListenTaskEntity entity);

    int updateTaskWithJson(AiListenTaskEntity entity);

    List<Integer> selectSubscribedUserIds(@Param("taskId") Long taskId);

    int deleteSubscriptionsByTaskId(@Param("taskId") Long taskId);

    int insertSubscription(AiListenTaskSubEntities.SubscriptionEntity entity);

    List<Integer> selectOrderedSkillIds(@Param("taskId") Long taskId);

    int deleteTaskSkillsByTaskId(@Param("taskId") Long taskId);

    int insertTaskSkill(AiListenTaskSubEntities.TaskSkillEntity entity);

    int insertBackfillWithJson(AiListenTaskSubEntities.BackfillEntity entity);

    int updateBackfillProgress(AiListenTaskSubEntities.BackfillEntity entity);

    List<AiListenTaskSubEntities.BackfillEntity> selectBackfillsByTask(@Param("taskId") Long taskId,
                                                                       @Param("offset") int offset,
                                                                       @Param("limit") int limit);

    long countBackfillsByTask(@Param("taskId") Long taskId);

    List<AiListenTaskSubEntities.BackfillEntity> selectPendingBackfills(@Param("limit") int limit);

    int insertEventWithJson(AiListenTaskSubEntities.EventEntity entity);

    List<AiListenTaskSubEntities.EventEntity> selectEventsByTask(@Param("taskId") Long taskId,
                                                                 @Param("offset") int offset,
                                                                 @Param("limit") int limit);

    long countEventsByTask(@Param("taskId") Long taskId);
}
