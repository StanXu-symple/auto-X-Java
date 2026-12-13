package com.autox.qq.service;

import com.autox.common.dto.IngestedTweetEventDTO;
import com.autox.common.vo.PaginatedVO;
import com.autox.qq.dto.QqRequestsDTO;
import com.autox.qq.entity.QqBotAccountEntity;
import com.autox.qq.vo.QqResponsesVO;

import java.util.List;
import java.util.Map;

/**
 * 腾讯 QQ 渠道核心业务服务接口（面向接口编程）
 */
public interface QqChannelService {

    /**
     * 启动时一次性幂等初始化默认 6 项占位符映射（删除后重启不会恢复）
     */
    void ensureDefaultPlaceholdersSeeded();

    QqResponsesVO.OverviewVO getOverview();

    /**
     * 查询机器人列表（当 page != null 时返回 PaginatedVO，否则返回 List，与前端双模式契约严格对齐）
     */
    Object listBots(Integer page, Integer pageSize);

    QqBotAccountEntity getBotEntityOrNull(Integer botId);

    QqResponsesVO.BotAccountVO createBot(QqRequestsDTO.BotCreateDTO request);

    QqResponsesVO.BotAccountVO updateBot(Integer id, QqRequestsDTO.BotUpdateDTO request);

    QqResponsesVO.BotTestResultVO testBot(Integer id);

    void deleteBot(Integer id);

    List<QqResponsesVO.JoinedGroupVO> listJoinedGroups(Integer botId);

    /**
     * 查询群通知目标（当 page != null 时返回 PaginatedVO，否则返回 List）
     */
    Object listTargets(Integer page, Integer pageSize);

    QqResponsesVO.TargetVO createTarget(QqRequestsDTO.TargetSaveDTO request);

    QqResponsesVO.TargetVO updateTarget(Integer id, QqRequestsDTO.TargetSaveDTO request);

    Map<String, Object> testTarget(Integer id);

    void deleteTarget(Integer id);

    PaginatedVO<QqResponsesVO.DeliveryVO> listDeliveries(int page, int pageSize, String status, Integer taskId);

    Map<String, Object> retryDelivery(Long id);

    void deleteDelivery(Long id);

    void clearAllDeliveries();

    QqResponsesVO.BatchPushResultVO batchPushTweets(QqRequestsDTO.BatchPushDTO request);

    /**
     * 供文章管理与 AI 自动发布模块调用：向指定机器人的多个 QQ 群写入文章投递记录
     */
    List<Long> enqueueArticlePublishDeliveries(Long articleId,
                                               String publishAttemptId,
                                               Integer botId,
                                               List<String> groupOpenids,
                                               String title,
                                               String content);

    List<Map<String, String>> listPlaceholderSourceFields();

    /**
     * 查询占位符列表（当 page != null 时返回 PaginatedVO，否则返回 List）
     */
    Object listPlaceholders(Integer page, Integer pageSize);

    QqResponsesVO.PlaceholderVO createPlaceholder(QqRequestsDTO.PlaceholderSaveDTO request);

    QqResponsesVO.PlaceholderVO updatePlaceholder(Integer id, QqRequestsDTO.PlaceholderSaveDTO request);

    void deletePlaceholder(Integer id);

    PaginatedVO<QqResponsesVO.MessageTemplateVO> listMessageTemplates(int page, int pageSize, String search);

    QqResponsesVO.MessageTemplateVO getMessageTemplate(Integer id);

    QqResponsesVO.MessageTemplateVO createMessageTemplate(QqRequestsDTO.MessageTemplateSaveDTO request);

    QqResponsesVO.MessageTemplateVO updateMessageTemplate(Integer id, QqRequestsDTO.MessageTemplateSaveDTO request);

    void deleteMessageTemplate(Integer id);

    /**
     * 查询定时任务（当 page != null 时返回含 enabled_total 的 ScheduledTaskPageVO，否则返回 List）
     */
    Object listScheduledTasks(Integer page, Integer pageSize);

    QqResponsesVO.ScheduledTaskVO createScheduledTask(QqRequestsDTO.ScheduledTaskSaveDTO request);

    QqResponsesVO.ScheduledTaskVO updateScheduledTask(Integer id, QqRequestsDTO.ScheduledTaskSaveDTO request);

    QqResponsesVO.BatchPushResultVO pushScheduledTaskNow(Integer id);

    void deleteScheduledTask(Integer id);

    void clearScheduledTaskHistory(Integer id);

    /**
     * 新推文入库时自动匹配启用的 QQ 群目标并生成幂等投递记录
     */
    void enqueueMatchingTargetsForTweets(List<IngestedTweetEventDTO> tweets);

    /**
     * 后台定时推进到期的 QQ 定时任务并消费投递 Outbox 队列
     */
    void processDueScheduledTasksAndDeliveries();

    /**
     * 处理腾讯 QQ 开放平台 Webhook 回调（op=13 地址验签与 op=0 入群/退群/@消息事件）
     */
    Map<String, Object> handleTencentWebhook(String signatureHex, String timestampHeader, String rawBody);
}
