package com.autox.ai.mapper;

import com.autox.ai.entity.AiUserProfileEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 作者长期画像 Mapper 接口（SQL 定义位于 resources/mapper/ai/AiUserProfileMapper.xml）
 */
@Mapper
public interface AiUserProfileMapper extends BaseMapper<AiUserProfileEntity> {

    int upsertProfileWithJson(AiUserProfileEntity entity);
}
