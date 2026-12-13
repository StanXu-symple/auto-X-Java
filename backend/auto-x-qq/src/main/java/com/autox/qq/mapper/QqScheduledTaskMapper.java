package com.autox.qq.mapper;

import com.autox.qq.entity.QqScheduledTaskBotEntity;
import com.autox.qq.entity.QqScheduledTaskEntity;
import com.autox.qq.entity.QqScheduledTaskGroupEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * QQ 定时任务 Mapper 接口（SQL 定义位于 resources/mapper/qq/QqScheduledTaskMapper.xml）
 */
@Mapper
public interface QqScheduledTaskMapper extends BaseMapper<QqScheduledTaskEntity> {

    List<Integer> selectBotIdsByTaskId(@Param("taskId") Integer taskId);

    List<QqScheduledTaskGroupEntity> selectGroupsByTaskId(@Param("taskId") Integer taskId);

    int deleteBotsByTaskId(@Param("taskId") Integer taskId);

    int deleteGroupsByTaskId(@Param("taskId") Integer taskId);

    int insertTaskBot(QqScheduledTaskBotEntity entity);

    int insertTaskGroup(QqScheduledTaskGroupEntity entity);

    List<QqScheduledTaskEntity> selectDueEnabledTasks(@Param("now") Instant now, @Param("limit") int limit);
}
