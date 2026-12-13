package com.autox.qq.components;

import com.autox.common.constant.DatePatternConstants;
import com.autox.common.enums.ErrorCodeEnum;
import com.autox.common.exception.BusinessException;
import com.autox.poller.entity.MonitoredUserEntity;
import com.autox.poller.entity.TweetEntity;
import com.autox.qq.constant.QqConstants;
import com.autox.qq.entity.QqPlaceholderEntity;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;

/**
 * QQ 消息模板校验与占位符动态渲染组件
 * 严格校验自定义变量与系统占位符不冲突（qq_template_collision）、无未知占位符（qq_template_unknown），
 * 并支持将推文字段与作者昵称渲染为最终推送文本
 */
@Component
public class QqTemplateRendererComponent {

    private static final DateTimeFormatter UTC_DISPLAY_FMT =
            DateTimeFormatter.ofPattern(DatePatternConstants.DISPLAY_DATETIME).withZone(DatePatternConstants.UTC_ZONE);

    /**
     * 提取模板字符串中的所有占位符名称（不含外层花括号）
     */
    public Set<String> extractTemplateVariableNames(String template) {
        if (template == null || template.isBlank()) {
            return Collections.emptySet();
        }
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = QqConstants.TEMPLATE_VAR_EXTRACT_PATTERN.matcher(template);
        while (matcher.find()) {
            String varName = matcher.group(1).trim();
            if (!varName.matches("^[a-z][a-z0-9_]{0,63}$")) {
                throw new BusinessException(ErrorCodeEnum.QQ_TEMPLATE_INVALID);
            }
            names.add(varName);
        }
        return names;
    }

    /**
     * 校验群通知目标或消息模板的占位符与自定义变量合法性
     */
    public void validateTemplate(String template,
                                 Map<String, String> customVariables,
                                 List<QqPlaceholderEntity> configuredPlaceholders) {
        if (template == null || template.isBlank()) {
            throw new BusinessException(ErrorCodeEnum.UNPROCESSABLE_ENTITY, "消息模板内容不能为空");
        }
        Map<String, String> safeVars = customVariables != null ? customVariables : Collections.emptyMap();
        Set<String> placeholderKeys = new LinkedHashSet<>();
        for (QqPlaceholderEntity ph : configuredPlaceholders) {
            String raw = ph.getPlaceholder();
            if (raw != null && raw.length() > 2) {
                placeholderKeys.add(raw.substring(1, raw.length() - 1));
            }
        }

        for (String customKey : safeVars.keySet()) {
            if (placeholderKeys.contains(customKey)) {
                throw new BusinessException(ErrorCodeEnum.QQ_TEMPLATE_COLLISION);
            }
        }

        Set<String> usedVars = extractTemplateVariableNames(template);
        List<String> unknown = usedVars.stream()
                .filter(v -> !placeholderKeys.contains(v) && !safeVars.containsKey(v))
                .sorted()
                .toList();
        if (!unknown.isEmpty()) {
            throw new BusinessException(
                    ErrorCodeEnum.QQ_TEMPLATE_UNKNOWN,
                    "未配置占位符：" + String.join(", ", unknown)
            );
        }
    }

    /**
     * 结合数据库占位符映射、自定义变量、推文及作者实体渲染最终文本消息
     */
    public String renderTweetNotification(String template,
                                          Map<String, String> customVariables,
                                          List<QqPlaceholderEntity> configuredPlaceholders,
                                          TweetEntity tweet,
                                          MonitoredUserEntity user,
                                          String targetTitle) {
        Map<String, String> values = new HashMap<>();
        if (customVariables != null) {
            values.putAll(customVariables);
        }
        for (QqPlaceholderEntity ph : configuredPlaceholders) {
            String raw = ph.getPlaceholder();
            if (raw != null && raw.length() > 2) {
                String key = raw.substring(1, raw.length() - 1);
                values.put(key, resolveSourceField(ph.getSourceField(), tweet, user, targetTitle));
            }
        }

        StringBuilder rendered = new StringBuilder();
        Matcher matcher = QqConstants.TEMPLATE_VAR_EXTRACT_PATTERN.matcher(template);
        while (matcher.find()) {
            String key = matcher.group(1).trim();
            String replacement = values.getOrDefault(key, "");
            matcher.appendReplacement(rendered, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rendered);
        return rendered.toString();
    }

    private String resolveSourceField(String field,
                                      TweetEntity tweet,
                                      MonitoredUserEntity user,
                                      String targetTitle) {
        String username = user != null && user.getUsername() != null ? user.getUsername() : "x";
        String displayName = user != null && user.getDisplayName() != null && !user.getDisplayName().isBlank()
                ? user.getDisplayName()
                : username;
        return switch (field) {
            case "display_name" -> displayName;
            case "username" -> username;
            case "author_id" -> nullToEmpty(tweet.getAuthorId());
            case "title" -> targetTitle != null ? targetTitle : "X 动态更新";
            case "url" -> "https://x.com/" + username + "/status/" + tweet.getTweetId();
            case "text" -> nullToEmpty(tweet.getText());
            case "tweet_id" -> nullToEmpty(tweet.getTweetId());
            case "tweet_type" -> nullToEmpty(tweet.getTweetType());
            case "lang" -> nullToEmpty(tweet.getLang());
            case "conversation_id" -> nullToEmpty(tweet.getConversationId());
            case "posted_at" -> formatInstant(tweet.getPostedAt());
            case "fetched_at" -> formatInstant(tweet.getFetchedAt());
            case "like_count" -> String.valueOf(tweet.getLikeCount() == null ? 0 : tweet.getLikeCount());
            case "retweet_count" -> String.valueOf(tweet.getRetweetCount() == null ? 0 : tweet.getRetweetCount());
            case "reply_count" -> String.valueOf(tweet.getReplyCount() == null ? 0 : tweet.getReplyCount());
            case "quote_count" -> String.valueOf(tweet.getQuoteCount() == null ? 0 : tweet.getQuoteCount());
            case "bookmark_count" -> String.valueOf(tweet.getBookmarkCount() == null ? 0 : tweet.getBookmarkCount());
            case "impression_count" -> String.valueOf(tweet.getImpressionCount() == null ? 0L : tweet.getImpressionCount());
            default -> "";
        };
    }

    private String formatInstant(Instant instant) {
        return instant == null ? "" : UTC_DISPLAY_FMT.format(instant);
    }

    private String nullToEmpty(String text) {
        return text == null ? "" : text;
    }
}
