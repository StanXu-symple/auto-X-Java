package com.autox.ai.mapper;

import com.autox.ai.entity.AiPublishDispatchEntity;
import com.autox.ai.entity.ArticlePublishAttemptEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * 文章发布历史与 AI 自动发布分发 Mapper 接口（SQL 定义位于 resources/mapper/article/ArticlePublishMapper.xml）
 */
@Mapper
public interface ArticlePublishMapper extends BaseMapper<AiPublishDispatchEntity> {

    int insertPublishAttempt(ArticlePublishAttemptEntity entity);

    int updatePublishAttempt(ArticlePublishAttemptEntity entity);

    ArticlePublishAttemptEntity selectAttemptById(@Param("attemptId") String attemptId);

    List<ArticlePublishAttemptEntity> selectAttemptsByArticle(@Param("articleId") Long articleId,
                                                              @Param("offset") int offset,
                                                              @Param("limit") int limit);

    long countAttemptsByArticle(@Param("articleId") Long articleId);

    /** 仅允许到期且尚未入队的分发在投递事务内取得一次入队权。 */
    int markQqEnqueued(@Param("id") Long id, @Param("attemptId") String attemptId, @Param("now") Instant now);

    int insertDispatchIdempotent(AiPublishDispatchEntity entity);

    List<AiPublishDispatchEntity> selectDispatchesByJobIds(@Param("jobIds") List<Long> jobIds);

    List<AiPublishDispatchEntity> selectDispatchesByDraftIds(@Param("draftIds") List<Long> draftIds);

    AiPublishDispatchEntity selectDispatchByXhsJobId(@Param("xhsJobId") String xhsJobId);

    List<AiPublishDispatchEntity> selectDueDispatches(@Param("now") Instant now, @Param("limit") int limit);
}
