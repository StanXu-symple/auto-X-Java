package com.autox.common.constant;

import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * 时间格式与时区常量类
 * 所有数据库持久化与接口交互时间统一采用 UTC 标准
 */
public final class DatePatternConstants {

    private DatePatternConstants() {
    }

    /**
     * 标准 UTC 时区偏移
     */
    public static final ZoneOffset UTC_OFFSET = ZoneOffset.UTC;

    /**
     * 标准 UTC ZoneId
     */
    public static final ZoneId UTC_ZONE = ZoneId.of("UTC");

    /**
     * 中国标准时区（用于 QQ 定时任务本地时刻换算）
     */
    public static final ZoneId SHANGHAI_ZONE = ZoneId.of("Asia/Shanghai");

    /**
     * ISO-8601 UTC 标准输出格式
     */
    public static final String ISO_UTC_DATETIME = "yyyy-MM-dd'T'HH:mm:ss'Z'";

    /**
     * 标准可读日期时间格式（用于 QQ 占位符时间渲染）
     */
    public static final String DISPLAY_DATETIME = "yyyy-MM-dd HH:mm:ss";

    /**
     * 标准日期格式
     */
    public static final String ISO_DATE = "yyyy-MM-dd";
}
