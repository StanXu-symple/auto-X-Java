package com.autox.qq.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * QQ 渠道管理各类请求入参 DTO 集合
 */
public final class QqRequestsDTO {

    private QqRequestsDTO() {
    }

    @Data
    public static class BotCreateDTO {
        @NotBlank(message = "机器人名称不能为空")
        private String name;

        @NotBlank(message = "AppID 不能为空")
        private String appId;

        @NotBlank(message = "AppSecret 不能为空")
        private String appSecret;

        private Boolean isEnabled = Boolean.TRUE;
    }

    @Data
    public static class BotUpdateDTO {
        private String name;
        private String appId;
        private String appSecret;
        private Boolean isEnabled;
    }

    @Data
    public static class TargetSaveDTO {
        private Integer botId;
        private String name;
        private String groupOpenid;
        private Boolean isEnabled;
        private Boolean allMonitoredUsers;
        private List<Integer> monitoredUserIds;
        private String listenMode;
        private Integer initialSyncDays;
        private String messageTemplate;
        private Map<String, String> templateVariables;
    }

    @Data
    public static class BatchPushDTO {
        @NotNull(message = "请选择发送机器人")
        private Integer botId;

        private List<String> groupOpenids;

        private List<Long> tweetIds;
    }

    @Data
    public static class PlaceholderSaveDTO {
        @NotBlank(message = "占位符名称不能为空")
        private String placeholder;

        @NotBlank(message = "映射来源字段不能为空")
        private String sourceField;
    }

    @Data
    public static class MessageTemplateSaveDTO {
        @NotBlank(message = "模板名称不能为空")
        private String name;

        @NotBlank(message = "模板内容不能为空")
        private String messageTemplate;

        private Map<String, String> templateVariables;
    }

    @Data
    public static class ScheduledTaskSaveDTO {
        @NotBlank(message = "定时任务名称不能为空")
        private String name;

        @NotBlank(message = "发送消息正文不能为空")
        private String message;

        @NotBlank(message = "执行频率不能为空")
        private String frequency;

        private Integer intervalValue = 1;

        private String runTime = "09:00:00";

        private List<Integer> weekdays;

        private Integer monthDay;

        private Boolean isEnabled = Boolean.TRUE;

        private Boolean sendImmediately = Boolean.FALSE;

        private List<Integer> botIds;

        private List<TaskGroupItemDTO> groups;
    }

    @Data
    public static class TaskGroupItemDTO {
        private Integer botId;
        private String groupOpenid;
    }
}
