package com.autox.ai.mapper;

import com.autox.ai.entity.AiDataSourceEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 数据源配置 Mapper 接口（SQL 定义位于 resources/mapper/ai/AiDataSourceMapper.xml）
 */
@Mapper
public interface AiDataSourceMapper extends BaseMapper<AiDataSourceEntity> {

    int upsertDataSource(AiDataSourceEntity entity);
}
