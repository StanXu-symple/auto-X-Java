package com.autox.qq.components;

import com.autox.common.constant.DatePatternConstants;
import com.autox.qq.enums.QqScheduleFrequencyEnum;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * QQ 定时任务下一次执行时间推算组件
 * 支持按秒、按分钟、按小时、按天、按周（指定星期集合）与按月（自动兼容月末短月）推算下一次 UTC 触发时刻
 */
@Component
public class QqScheduleCalculatorComponent {

    public Instant computeNextRunAt(String frequencyCode,
                                    Integer intervalValue,
                                    String runTimeStr,
                                    List<Integer> weekdays,
                                    Integer monthDay,
                                    Instant baseNow) {
        QqScheduleFrequencyEnum frequency = QqScheduleFrequencyEnum.fromCode(frequencyCode);
        int interval = intervalValue == null || intervalValue < 1 ? 1 : intervalValue;
        Instant now = baseNow != null ? baseNow : Instant.now();

        return switch (frequency) {
            case SECONDLY -> now.plusSeconds(interval);
            case MINUTELY -> now.plusSeconds(interval * 60L);
            case HOURLY -> now.plusSeconds(interval * 3600L);
            case DAILY -> computeDailyNext(now, interval, parseLocalTime(runTimeStr));
            case WEEKLY -> computeWeeklyNext(now, weekdays, parseLocalTime(runTimeStr));
            case MONTHLY -> computeMonthlyNext(now, monthDay, parseLocalTime(runTimeStr));
        };
    }

    private Instant computeDailyNext(Instant now, int intervalDays, LocalTime targetTime) {
        ZonedDateTime zdt = now.atZone(DatePatternConstants.SHANGHAI_ZONE);
        ZonedDateTime candidate = zdt.with(targetTime);
        if (!candidate.toInstant().isAfter(now)) {
            candidate = candidate.plusDays(intervalDays);
        }
        return candidate.toInstant();
    }

    private Instant computeWeeklyNext(Instant now, List<Integer> weekdays, LocalTime targetTime) {
        Set<Integer> allowedDays = new TreeSet<>();
        if (weekdays != null) {
            for (Integer d : weekdays) {
                if (d != null && d >= 1 && d <= 7) {
                    allowedDays.add(d);
                }
            }
        }
        if (allowedDays.isEmpty()) {
            allowedDays.add(1);
        }
        ZonedDateTime zdt = now.atZone(DatePatternConstants.SHANGHAI_ZONE);
        for (int offset = 0; offset <= 14; offset++) {
            ZonedDateTime day = zdt.plusDays(offset).with(targetTime);
            int isoDay = day.getDayOfWeek().getValue();
            if (allowedDays.contains(isoDay) && day.toInstant().isAfter(now)) {
                return day.toInstant();
            }
        }
        return zdt.plusDays(7).with(targetTime).toInstant();
    }

    private Instant computeMonthlyNext(Instant now, Integer monthDay, LocalTime targetTime) {
        int desiredDay = monthDay == null || monthDay < 1 ? 1 : Math.min(monthDay, 31);
        ZonedDateTime zdt = now.atZone(DatePatternConstants.SHANGHAI_ZONE);
        for (int monthOffset = 0; monthOffset <= 12; monthOffset++) {
            YearMonth ym = YearMonth.from(zdt.plusMonths(monthOffset));
            int actualDay = Math.min(desiredDay, ym.lengthOfMonth());
            ZonedDateTime candidate = zdt.plusMonths(monthOffset)
                    .withDayOfMonth(actualDay)
                    .with(targetTime);
            if (candidate.toInstant().isAfter(now)) {
                return candidate.toInstant();
            }
        }
        return zdt.plusMonths(1).with(targetTime).toInstant();
    }

    private LocalTime parseLocalTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return LocalTime.of(9, 0, 0);
        }
        String trimmed = raw.trim();
        if (trimmed.length() == 5) {
            trimmed = trimmed + ":00";
        }
        try {
            return LocalTime.parse(trimmed);
        } catch (Exception ex) {
            return LocalTime.of(9, 0, 0);
        }
    }
}
