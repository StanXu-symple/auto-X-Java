package com.autox.ai.mapper;

import com.autox.ai.entity.AiDraftEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文章与 AI 草稿 Mapper 接口（SQL 定义位于 resources/mapper/article/AiDraftArticleMapper.xml）
 */
@Mapper
public interface AiDraftArticleMapper extends BaseMapper<AiDraftEntity> {

    int insertDraftWithJson(AiDraftEntity entity);

    int updateDraftOptimistic(AiDraftEntity entity);

    int updatePublishState(AiDraftEntity entity);

    AiDraftEntity selectByJobId(@Param("jobId") Long jobId);

    List<AiDraftEntity> selectByJobIds(@Param("jobIds") List<Long> jobIds);
}
