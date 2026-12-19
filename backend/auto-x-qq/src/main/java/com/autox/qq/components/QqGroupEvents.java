package com.autox.qq.components;

import com.autox.qq.constant.QqConstants;
import com.autox.qq.entity.QqBotAccountEntity;
import com.autox.qq.entity.QqJoinedGroupEntity;
import com.autox.qq.mapper.QqJoinedGroupMapper;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.DateTimeException;

/** 回调和长连接共用同一条群状态写入路径，依赖唯一键幂等更新。 */
@Component
@RequiredArgsConstructor
public class QqGroupEvents {
    private final QqJoinedGroupMapper mapper;

    /** 仅处理入群、退群和群内提及机器人事件。 */
    public void accept(QqBotAccountEntity bot, JsonNode frame) {
        String type = frame.path("t").asText();
        String groupId = frame.path("d").path("group_openid").asText("");
        boolean removed = QqConstants.EVENT_GROUP_DEL_ROBOT.equalsIgnoreCase(type);
        if (groupId.isBlank() || !(removed || QqConstants.EVENT_GROUP_ADD_ROBOT.equalsIgnoreCase(type)
                || QqConstants.EVENT_GROUP_AT_MESSAGE.equalsIgnoreCase(type))) return;

        Instant now = Instant.now();
        QqJoinedGroupEntity group = new QqJoinedGroupEntity();
        group.setBotId(bot.getId());
        group.setAppId(bot.getAppId());
        group.setGroupOpenid(groupId);
        group.setIsJoined(!removed);
        group.setLastEventAt(eventTime(frame.path("d").path("timestamp"), now));
        group.setCreatedAt(now);
        group.setUpdatedAt(now);
        mapper.upsertJoinedGroup(group);
    }

    /** 重放事件按平台时间排序；兼容秒级时间戳与带时区的时间字符串。 */
    private Instant eventTime(JsonNode timestamp, Instant fallback) {
        if (timestamp.isNull() || timestamp.isMissingNode()) return fallback;
        try {
            if (timestamp.isIntegralNumber()) return Instant.ofEpochSecond(timestamp.longValue());
            return Instant.parse(timestamp.asText());
        } catch (DateTimeException ex) {
            return fallback;
        }
    }
}
