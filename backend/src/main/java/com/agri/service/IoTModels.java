package com.agri.service;

import com.agri.common.ApiException;
import com.agri.mapper.AgriStore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static com.agri.service.AgricultureService.MAX_ID;

public final class IoTModels {
    private IoTModels() {}

    public static final long ONLINE_SECONDS = 180;
    public static final long COMMAND_SECONDS = 30;

    public enum DeviceType { SENSOR, PUMP, FAN, CURTAIN, LIGHT }
    public enum OnlineStatus { ONLINE, OFFLINE }
    public enum RunStatus { RUNNING, STOPPED, FAULT, UNKNOWN }
    public enum Quality { VALID, INVALID, STALE }
    public enum Action { START, STOP }
    public enum AlertType { SENSOR_INVALID, DEVICE_FAULT, ENV_LIMIT, DEVICE_OFFLINE }
    public enum AlertLevel { INFO, WARNING, CRITICAL }
    public enum AlertStatus { NEW, ACKNOWLEDGED, RESOLVED, ARCHIVED }

    public enum MetricCode {
        AIR_TEMP("°C", "空气温度", -60, 100, 24),
        AIR_HUMIDITY("%RH", "空气湿度", 0, 100, 65),
        SOIL_MOISTURE("%", "土壤含水量", 0, 100, 38),
        WATER_PH("pH", "水体 pH", 0, 14, 7);

        public final String unit;
        public final String label;
        public final int demoValue;
        private final BigDecimal min;
        private final BigDecimal max;

        MetricCode(String unit, String label, int min, int max, int demoValue) {
            this.unit = unit;
            this.label = label;
            this.min = BigDecimal.valueOf(min);
            this.max = BigDecimal.valueOf(max);
            this.demoValue = demoValue;
        }

        public boolean valid(BigDecimal value) {
            return value != null && value.compareTo(min) >= 0 && value.compareTo(max) <= 0;
        }
    }

    public record DeviceInput(@NotBlank @Size(max = 50) String code, @NotBlank @Size(max = 50) String name,
                              @NotNull @Positive @Max(MAX_ID) Long plotId, @NotNull DeviceType type,
                              @NotNull @Size(max = 4) List<@NotNull MetricCode> metricCodes) {}
    public record ControlInput(@NotNull Action action, @NotNull UUID requestId) {}
    public record BatchInput(@NotNull @Size(min = 1, max = 20) List<@NotNull @Positive @Max(MAX_ID) Long> deviceIds,
                             @NotNull Action action, @NotNull UUID requestId) {}
    public record BatchItem(long deviceId, boolean accepted, Long commandId, String message) {}
    public record BatchResult(UUID batchId, List<BatchItem> results) {}
    public record LockInput(@NotNull Boolean locked, @NotBlank @Size(max = 200) String reason) {}
    public record ThresholdInput(@NotNull @Positive @Max(MAX_ID) Long plotId, @NotNull MetricCode metricCode,
                                 @Digits(integer = 12, fraction = 6) BigDecimal lowerLimit,
                                 @Digits(integer = 12, fraction = 6) BigDecimal upperLimit, @NotNull Boolean enabled) {}

    public record Reading(@NotNull MetricCode metricCode, @Digits(integer = 12, fraction = 6) BigDecimal value,
                          @NotNull OffsetDateTime collectedAt, @NotNull Boolean valid) {}
    public record Telemetry(@NotNull RunStatus runStatus, @NotNull @Size(max = 500) List<@NotNull @Valid Reading> readings) {}
    public record Receipt(@NotNull Boolean success, @Size(max = 200) String reason) {}

    public record Window(LocalDateTime start, LocalDateTime end) {
        public static Window of(OffsetDateTime start, OffsetDateTime end) {
            Duration span = Duration.between(start, end);
            if (span.isZero() || span.isNegative() || span.compareTo(Duration.ofDays(31)) > 0) {
                throw ApiException.invalid("请选择有效的时间范围，最长 31 天");
            }
            return new Window(local(start), local(end));
        }
    }

    static LocalDateTime local(OffsetDateTime time) {
        return time.withOffsetSameInstant(AgriStore.CHINA).toLocalDateTime();
    }
}
