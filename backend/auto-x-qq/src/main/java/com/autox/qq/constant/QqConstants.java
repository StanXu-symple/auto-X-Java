package com.autox.qq.constant;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 腾讯 QQ 开放平台机器人渠道常量类
 */
public final class QqConstants {

    private QqConstants() {
    }

    /**
     * 腾讯 QQ 机器人获取 AppAccessToken 接口地址
     */
    public static final String QQ_ACCESS_TOKEN_URL = "https://bots.qq.com/app/getAppAccessToken";

    /**
     * 腾讯 QQ 开放平台群消息发送接口模板地址
     */
    public static final String QQ_GROUP_MESSAGE_URL_TEMPLATE = "https://api.sgroup.qq.com/v2/groups/%s/messages";

    /**
     * QQ 开放平台鉴权头前缀
     */
    public static final String QQ_BOT_AUTH_PREFIX = "QQBot ";

    /**
     * 占位符名称合法格式正则（如 {author}、{posted_at}）
     */
    public static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("^\\{[a-z][a-z0-9_]{0,63}}$");

    /**
     * 模板内提取大括号变量名的正则
     */
    public static final Pattern TEMPLATE_VAR_EXTRACT_PATTERN = Pattern.compile("\\{([^{}]+)}");

    /**
     * Webhook 操作码：平台事件分发
     */
    public static final int WEBHOOK_OP_DISPATCH = 0;

    /**
     * Webhook 操作码：回调地址有效性验证
     */
    public static final int WEBHOOK_OP_VERIFY = 13;

    /**
     * 平台事件类型：机器人加入群聊
     */
    public static final String EVENT_GROUP_ADD_ROBOT = "GROUP_ADD_ROBOT";

    /**
     * 平台事件类型：机器人移出群聊
     */
    public static final String EVENT_GROUP_DEL_ROBOT = "GROUP_DEL_ROBOT";

    /**
     * 平台事件类型：群内 @ 机器人消息
     */
    public static final String EVENT_GROUP_AT_MESSAGE = "GROUP_AT_MESSAGE_CREATE";

    /**
     * 投递最大默认尝试次数
     */
    public static final int DEFAULT_DELIVERY_MAX_ATTEMPTS = 3;

    /**
     * 系统首次启动默认初始化的 6 项标准占位符映射
     */
    public static final List<Map<String, String>> DEFAULT_PLACEHOLDERS = List.of(
            Map.of("placeholder", "{author}", "source_field", "display_name"),
            Map.of("placeholder", "{username}", "source_field", "username"),
            Map.of("placeholder", "{text}", "source_field", "text"),
            Map.of("placeholder", "{url}", "source_field", "url"),
            Map.of("placeholder", "{posted_at}", "source_field", "posted_at"),
            Map.of("placeholder", "{title}", "source_field", "title")
    );

    /**
     * 支持映射给占位符的全部字段元数据列表
     */
    public static final List<Map<String, String>> PLACEHOLDER_SOURCE_FIELDS = List.of(
            Map.of("value", "display_name", "label", "昵称（为空时使用账号）", "category", "author"),
            Map.of("value", "username", "label", "账号（不含 @）", "category", "author"),
            Map.of("value", "author_id", "label", "X 作者 ID", "category", "author"),
            Map.of("value", "title", "label", "系统生成：默认推送标题", "category", "system"),
            Map.of("value", "url", "label", "系统生成：原文链接", "category", "system"),
            Map.of("value", "text", "label", "正文", "category", "tweet"),
            Map.of("value", "tweet_id", "label", "X 推文 ID", "category", "tweet"),
            Map.of("value", "tweet_type", "label", "内容类型（original/reply/retweet）", "category", "tweet"),
            Map.of("value", "lang", "label", "语言", "category", "tweet"),
            Map.of("value", "conversation_id", "label", "会话 ID", "category", "tweet"),
            Map.of("value", "posted_at", "label", "发布时间（UTC）", "category", "tweet"),
            Map.of("value", "fetched_at", "label", "采集时间（UTC）", "category", "tweet"),
            Map.of("value", "like_count", "label", "点赞数", "category", "metrics"),
            Map.of("value", "retweet_count", "label", "转推数", "category", "metrics"),
            Map.of("value", "reply_count", "label", "回复数", "category", "metrics"),
            Map.of("value", "quote_count", "label", "引用数", "category", "metrics"),
            Map.of("value", "bookmark_count", "label", "收藏数", "category", "metrics"),
            Map.of("value", "impression_count", "label", "浏览数", "category", "metrics")
    );
}
