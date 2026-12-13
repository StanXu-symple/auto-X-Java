package com.autox.qq.enums;

import lombok.Getter;

/**
 * QQ 定时消息任务执行频率枚举
 */
@Getter
public enum QqScheduleFrequencyEnum {

    SECONDLY("secondly", "按秒间隔"),
    MINUTELY("minutely", "按分钟间隔"),
    HOURLY("hourly", "按小时间隔"),
    DAILY("daily", "按天定时"),
    WEEKLY("weekly", "按周指定星期"),
    MONTHLY("monthly", "按月指定日期");

    private final String code;
    private final String description;

    QqScheduleFrequencyEnum(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static QqScheduleFrequencyEnum fromCode(String code) {
        for (QqScheduleFrequencyEnum item : values()) {
            if (item.code.equalsIgnoreCase(code)) {
                return item;
            }
        }
        throw new IllegalArgumentException("不支持的定时频率类型: " + code);
    }
}
