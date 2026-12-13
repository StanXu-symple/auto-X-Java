package com.autox.skill.mapper;

import com.autox.skill.entity.AiSettingEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 创作设置 Mapper 接口（SQL 定义位于 resources/mapper/skill/AiSettingMapper.xml）
 */
@Mapper
public interface AiSettingMapper extends BaseMapper<AiSettingEntity> {

    int insertSettingIfAbsent(AiSettingEntity entity);
}
