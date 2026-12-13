package com.autox.skill.mapper;

import com.autox.skill.entity.AiSkillEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * AI 提示词与 Skills Mapper 接口（SQL 定义位于 resources/mapper/skill/AiSkillMapper.xml）
 */
@Mapper
public interface AiSkillMapper extends BaseMapper<AiSkillEntity> {

    int insertBuiltinSkillIfAbsent(AiSkillEntity entity);

    int insertSkillWithJson(AiSkillEntity entity);

    int updateSkillWithJson(AiSkillEntity entity);

    AiSkillEntity selectBySourceKey(@Param("sourceKey") String sourceKey);

    AiSkillEntity selectByName(@Param("name") String name);
}
