package com.autox.qq.controller;

import com.autox.common.constant.ApiPathConstants;
import com.autox.common.vo.MessageVO;
import com.autox.common.vo.PaginatedVO;
import com.autox.qq.dto.QqRequestsDTO;
import com.autox.qq.service.QqChannelService;
import com.autox.qq.vo.QqResponsesVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Auto-X 腾讯 QQ 渠道管理台接口控制器
 */
@RestController
@RequestMapping(ApiPathConstants.API_V1_PREFIX + "/qq")
public class QqAdminController {

    private final QqChannelService qqChannelService;

    public QqAdminController(QqChannelService qqChannelService) {
        this.qqChannelService = qqChannelService;
    }

    @GetMapping("/overview")
    public QqResponsesVO.OverviewVO queryOverview() {
        return qqChannelService.getOverview();
    }

    @GetMapping("/bots")
    public Object queryBots(@RequestParam(name = "page", required = false) Integer page,
                            @RequestParam(name = "page_size", required = false) Integer pageSize) {
        return qqChannelService.listBots(page, pageSize);
    }

    @PostMapping("/bots")
    public QqResponsesVO.BotAccountVO addBot(@Valid @RequestBody QqRequestsDTO.BotCreateDTO body) {
        return qqChannelService.createBot(body);
    }

    @PatchMapping("/bots/{id}")
    public QqResponsesVO.BotAccountVO modifyBot(@PathVariable("id") Integer id,
                                                @RequestBody QqRequestsDTO.BotUpdateDTO body) {
        return qqChannelService.updateBot(id, body);
    }

    @PostMapping("/bots/{id}/test")
    public QqResponsesVO.BotTestResultVO verifyBot(@PathVariable("id") Integer id) {
        return qqChannelService.testBot(id);
    }

    @DeleteMapping("/bots/{id}")
    public MessageVO removeBot(@PathVariable("id") Integer id) {
        qqChannelService.deleteBot(id);
        return MessageVO.of("QQ 机器人已删除");
    }

    @GetMapping("/bots/{botId}/groups")
    public List<QqResponsesVO.JoinedGroupVO> queryBotJoinedGroups(@PathVariable("botId") Integer botId) {
        return qqChannelService.listJoinedGroups(botId);
    }

    @GetMapping("/targets")
    public Object queryTargets(@RequestParam(name = "page", required = false) Integer page,
                               @RequestParam(name = "page_size", required = false) Integer pageSize) {
        return qqChannelService.listTargets(page, pageSize);
    }

    @PostMapping("/targets")
    public QqResponsesVO.TargetVO addTarget(@RequestBody QqRequestsDTO.TargetSaveDTO body) {
        return qqChannelService.createTarget(body);
    }

    @PatchMapping("/targets/{id}")
    public QqResponsesVO.TargetVO modifyTarget(@PathVariable("id") Integer id,
                                               @RequestBody QqRequestsDTO.TargetSaveDTO body) {
        return qqChannelService.updateTarget(id, body);
    }

    @PostMapping("/targets/{id}/test")
    public Map<String, Object> verifyTarget(@PathVariable("id") Integer id) {
        return qqChannelService.testTarget(id);
    }

    @DeleteMapping("/targets/{id}")
    public MessageVO removeTarget(@PathVariable("id") Integer id) {
        qqChannelService.deleteTarget(id);
        return MessageVO.of("群通知目标已删除");
    }

    @GetMapping("/deliveries")
    public PaginatedVO<QqResponsesVO.DeliveryVO> queryDeliveries(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "task_id", required = false) Integer taskId) {
        return qqChannelService.listDeliveries(page, pageSize, status, taskId);
    }

    @PostMapping("/deliveries/{id}/retry")
    public Map<String, Object> retrySingleDelivery(@PathVariable("id") Long id) {
        return qqChannelService.retryDelivery(id);
    }

    @DeleteMapping("/deliveries/{id}")
    public MessageVO removeDelivery(@PathVariable("id") Long id) {
        qqChannelService.deleteDelivery(id);
        return MessageVO.of("投递记录已删除");
    }

    @DeleteMapping("/deliveries")
    public MessageVO removeAllDeliveries() {
        qqChannelService.clearAllDeliveries();
        return MessageVO.of("投递记录已清空");
    }

    @PostMapping("/batch-push")
    public QqResponsesVO.BatchPushResultVO submitBatchPush(@Valid @RequestBody QqRequestsDTO.BatchPushDTO body) {
        return qqChannelService.batchPushTweets(body);
    }

    @GetMapping("/placeholders/fields")
    public List<Map<String, String>> queryPlaceholderSourceFields() {
        return qqChannelService.listPlaceholderSourceFields();
    }

    @GetMapping("/placeholders")
    public Object queryPlaceholders(@RequestParam(name = "page", required = false) Integer page,
                                    @RequestParam(name = "page_size", required = false) Integer pageSize) {
        return qqChannelService.listPlaceholders(page, pageSize);
    }

    @PostMapping("/placeholders")
    public QqResponsesVO.PlaceholderVO addPlaceholder(@Valid @RequestBody QqRequestsDTO.PlaceholderSaveDTO body) {
        return qqChannelService.createPlaceholder(body);
    }

    @PatchMapping("/placeholders/{id}")
    public QqResponsesVO.PlaceholderVO modifyPlaceholder(@PathVariable("id") Integer id,
                                                         @Valid @RequestBody QqRequestsDTO.PlaceholderSaveDTO body) {
        return qqChannelService.updatePlaceholder(id, body);
    }

    @DeleteMapping("/placeholders/{id}")
    public MessageVO removePlaceholder(@PathVariable("id") Integer id) {
        qqChannelService.deletePlaceholder(id);
        return MessageVO.of("占位符已删除");
    }

    @GetMapping("/message-templates")
    public PaginatedVO<QqResponsesVO.MessageTemplateVO> queryMessageTemplates(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "15") int pageSize,
            @RequestParam(name = "search", required = false) String search) {
        return qqChannelService.listMessageTemplates(page, pageSize, search);
    }

    @GetMapping("/message-templates/{id}")
    public QqResponsesVO.MessageTemplateVO querySingleTemplate(@PathVariable("id") Integer id) {
        return qqChannelService.getMessageTemplate(id);
    }

    @PostMapping("/message-templates")
    public QqResponsesVO.MessageTemplateVO addTemplate(@Valid @RequestBody QqRequestsDTO.MessageTemplateSaveDTO body) {
        return qqChannelService.createMessageTemplate(body);
    }

    @PutMapping("/message-templates/{id}")
    public QqResponsesVO.MessageTemplateVO modifyTemplate(@PathVariable("id") Integer id,
                                                          @Valid @RequestBody QqRequestsDTO.MessageTemplateSaveDTO body) {
        return qqChannelService.updateMessageTemplate(id, body);
    }

    @DeleteMapping("/message-templates/{id}")
    public MessageVO removeTemplate(@PathVariable("id") Integer id) {
        qqChannelService.deleteMessageTemplate(id);
        return MessageVO.of("消息模板已删除");
    }

    @GetMapping("/tasks")
    public Object queryScheduledTasks(@RequestParam(name = "page", required = false) Integer page,
                                      @RequestParam(name = "page_size", required = false) Integer pageSize) {
        return qqChannelService.listScheduledTasks(page, pageSize);
    }

    @PostMapping("/tasks")
    public QqResponsesVO.ScheduledTaskVO addScheduledTask(@Valid @RequestBody QqRequestsDTO.ScheduledTaskSaveDTO body) {
        return qqChannelService.createScheduledTask(body);
    }

    @PatchMapping("/tasks/{id}")
    public QqResponsesVO.ScheduledTaskVO modifyScheduledTask(@PathVariable("id") Integer id,
                                                             @Valid @RequestBody QqRequestsDTO.ScheduledTaskSaveDTO body) {
        return qqChannelService.updateScheduledTask(id, body);
    }

    @PostMapping("/tasks/{id}/push")
    public QqResponsesVO.BatchPushResultVO triggerTaskPush(@PathVariable("id") Integer id) {
        return qqChannelService.pushScheduledTaskNow(id);
    }

    @DeleteMapping("/tasks/{id}")
    public MessageVO removeScheduledTask(@PathVariable("id") Integer id) {
        qqChannelService.deleteScheduledTask(id);
        return MessageVO.of("定时任务已删除");
    }

    @DeleteMapping("/tasks/{id}/history")
    public MessageVO clearTaskHistory(@PathVariable("id") Integer id) {
        qqChannelService.clearScheduledTaskHistory(id);
        return MessageVO.of("任务推送历史已清除");
    }
}
