package com.autox.ai.mapper;

import com.autox.ai.entity.PromptGenerationEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;

/**
 * AI 提示词自动生成记录 Mapper 接口（SQL 定义位于 resources/mapper/ai/PromptGenerationMapper.xml）
 */
@Mapper
public interface PromptGenerationMapper extends BaseMapper<PromptGenerationEntity> {

    int insertWithJson(PromptGenerationEntity entity);

    int updateResultWithJson(PromptGenerationEntity entity);

    PromptGenerationEntity selectByAdminAndRequest(@Param("adminId") Integer adminId,
                                                   @Param("requestId") String requestId);

    PromptGenerationEntity claimOneDue(@Param("now") Instant now,
                                       @Param("leaseUntil") Instant leaseUntil,
                                       @Param("claimToken") String claimToken);
}
