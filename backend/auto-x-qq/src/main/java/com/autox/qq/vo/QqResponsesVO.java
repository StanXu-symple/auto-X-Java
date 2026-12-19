package com.autox.qq.vo;

import com.autox.common.vo.PaginatedVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * QQ 渠道管理各类响应视图对象集合
 */
public final class QqResponsesVO {

    private QqResponsesVO() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OverviewVO {
        private long totalBots;
        private long enabledBots;
        private long enabledTargets;
        private long queuedDeliveries;
        private long failedDeliveries;
        private String workerStatus;
        private Instant workerLastHeartbeat;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BotAccountVO {
        private Integer id;
        private String name;
        private String appId;
        private String secretHint;
        /** 网关在线状态，不代表凭据校验结果。 */
        private String onlineStatus;
        /** 最近一次连接失败的脱敏原因。 */
        private String gatewayError;
        private Boolean isEnabled;
        private String verificationStatus;
        private Integer version;
        private Instant lastVerifiedAt;
        private String lastError;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BotTestResultVO {
        private boolean valid;
        private String verificationStatus;
        private String message;
        private Instant checkedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JoinedGroupVO {
        private String groupOpenid;
        private String name;
        private Integer targetId;
        private Instant lastEventAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TargetVO {
        private Integer id;
        private Integer botId;
        private String botName;
        private String name;
        private String groupOpenid;
        private Boolean isEnabled;
        private Boolean allMonitoredUsers;
        private List<Integer> monitoredUserIds;
        private String listenMode;
        private Integer initialSyncDays;
        private String messageTemplate;
        private Map<String, String> templateVariables;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DeliveryVO {
        private Long id;
        private Integer taskId;
        private Integer targetId;
        private Long sourceTweetId;
        private Long articleId;
        private String kind;
        private String botName;
        private String botAppId;
        private String targetName;
        private String groupOpenid;
        private String messageBody;
        private String status;
        private Integer attempts;
        private Integer maxAttempts;
        private Instant nextAttemptAt;
        private String providerMessageId;
        private String lastError;
        private Instant startedAt;
        private Instant completedAt;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BatchPushResultVO {
        private String message;
        private List<Long> deliveryIds;
        private int batchCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlaceholderVO {
        private Integer id;
        private String placeholder;
        private String sourceField;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MessageTemplateVO {
        private Integer id;
        private String name;
        private String messageTemplate;
        private Map<String, String> templateVariables;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScheduledTaskVO {
        private Integer id;
        private String name;
        private String message;
        private String frequency;
        private Integer intervalValue;
        private String runTime;
        private List<Integer> weekdays;
        private Integer monthDay;
        private Boolean isEnabled;
        private Instant nextRunAt;
        private Instant lastRunAt;
        private List<Integer> botIds;
        private List<TaskGroupVO> groups;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskGroupVO {
        private Integer botId;
        private String groupOpenid;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class ScheduledTaskPageVO extends PaginatedVO<ScheduledTaskVO> {
        private long enabledTotal;

        public static ScheduledTaskPageVO of(PaginatedVO<ScheduledTaskVO> base, long enabledTotal) {
            ScheduledTaskPageVO vo = new ScheduledTaskPageVO();
            vo.setItems(base.getItems());
            vo.setTotal(base.getTotal());
            vo.setPage(base.getPage());
            vo.setPageSize(base.getPageSize());
            vo.setPages(base.getPages());
            vo.setEnabledTotal(enabledTotal);
            return vo;
        }
    }
}
