package com.autox.ai.service;

import com.autox.ai.dto.AiRequestsDTO;
import com.autox.ai.vo.AiResponsesVO;
import com.autox.api.vo.XhsVerificationVO;
import com.autox.common.vo.PaginatedVO;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 文章管理、素材存取、多渠道手动/自动发布分发及小红书结果对账服务接口（面向接口编程）
 */
public interface ArticlePublishService {

    PaginatedVO<AiResponsesVO.ArticleVO> listArticles(int page,
                                                      int pageSize,
                                                      String keyword,
                                                      String articleSource,
                                                      String publishStatus);

    AiResponsesVO.ArticleVO createUserArticle(AiRequestsDTO.ArticleCreateDTO request);

    AiResponsesVO.ArticleVO updateArticle(Long id, AiRequestsDTO.ArticleUpdateDTO request);

    void deleteArticle(Long id);

    Map<String, Object> uploadArticleImages(Integer adminId, List<MultipartFile> files);

    Path resolveArticleImagePath(String relativePath);

    AiResponsesVO.ArticlePublishResultVO publishArticleManually(Integer adminId,
                                                                Long articleId,
                                                                AiRequestsDTO.ArticlePublishDTO request);

    PaginatedVO<AiResponsesVO.ArticlePublishHistoryVO> listArticlePublishHistory(Long articleId, int page, int pageSize);

    AiResponsesVO.AutoPublishDispatchVO retryAutoPublishDispatch(Long dispatchId);

    AiResponsesVO.AutoPublishDispatchVO reconcileUncertainDispatch(Integer adminId,
                                                                   Long dispatchId,
                                                                   AiRequestsDTO.PublishReconcileDTO request);

    Map<String, Object> getXhsStatus(Integer adminId);

    Map<String, Object> saveXhsLogin(Integer adminId, AiRequestsDTO.XhsLoginDTO request);

    Map<String, Object> uploadXhsImages(Integer adminId, List<MultipartFile> files);

    Map<String, Object> publishDirectXhsNote(Integer adminId, AiRequestsDTO.XhsDirectPostDTO request);

    XhsVerificationVO getXhsVerification(Integer adminId, String version);

    /**
     * 接收独立 xhs-worker 通过 OpenFeign 发来的任务完成回调，从 PostgreSQL 读取权威结果并幂等更新业务状态
     */
    void handleXhsCompletionCallback(String jobId);

    /**
     * 后台定时推进 AI 自动发布分发记录及丢失回调的兜底对账
     */
    void processDueAutoPublishDispatches();
}
