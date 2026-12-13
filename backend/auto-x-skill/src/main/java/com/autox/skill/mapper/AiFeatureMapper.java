package com.autox.skill.mapper;

import com.autox.skill.entity.AiFeatureEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * AI 功能点 Mapper 接口（SQL 定义位于 resources/mapper/skill/AiFeatureMapper.xml）
 */
@Mapper
public interface AiFeatureMapper extends BaseMapper<AiFeatureEntity> {

    int insertFeatureIfAbsent(AiFeatureEntity entity);

    AiFeatureEntity selectByCode(@Param("code") String code);
}
