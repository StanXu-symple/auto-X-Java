package com.autox.qq.mapper;

import com.autox.qq.entity.QqJoinedGroupEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * QQ 已入群记录 Mapper 接口（SQL 定义位于 resources/mapper/qq/QqJoinedGroupMapper.xml）
 */
@Mapper
public interface QqJoinedGroupMapper extends BaseMapper<QqJoinedGroupEntity> {

    /**
     * 按事件时间单调递增幂等更新机器人入群/退群状态（避免乱序旧事件覆盖最新状态）
     */
    int upsertJoinedGroup(QqJoinedGroupEntity entity);

    List<QqJoinedGroupEntity> selectActiveByBotId(@Param("botId") Integer botId);
}
