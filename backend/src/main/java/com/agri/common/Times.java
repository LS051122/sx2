package com.agri.common;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

public final class Times {
    public static final ZoneOffset API_OFFSET = ZoneOffset.ofHours(8);

    private Times() {}

    public static LocalDateTime now(Clock clock) {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    public static LocalDateTime utc(OffsetDateTime time) {
        return time.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime().truncatedTo(ChronoUnit.MICROS);
    }

    public static OffsetDateTime api(LocalDateTime utc) {
        return utc == null ? null : utc.atOffset(ZoneOffset.UTC).withOffsetSameInstant(API_OFFSET);
    }

    public static void validateRange(OffsetDateTime start, OffsetDateTime end) {
        if (!end.isAfter(start) || Duration.between(start, end).compareTo(Duration.ofDays(31)) > 0) {
            throw BizException.badRequest("结束时间必须晚于开始时间，且查询跨度不得超过31天");
        }
    }
}
