package com.agri.iot;

import com.agri.common.SafeId;
import com.agri.data.Values.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class IotDtos {
    private IotDtos() {}

    public static final String UUID_PATTERN = "^[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$";

    public record DeviceInput(@NotBlank @Size(max = 50) String code, @NotBlank @Size(max = 50) String name,
                              @NotNull @SafeId Long plotId, @NotNull DeviceType type,
                              @NotNull List<@NotNull MetricCode> metricCodes) {}

    public record DeviceView(long id, String code, String name, long plotId, DeviceType type,
                             List<MetricCode> metricCodes, OnlineStatus onlineStatus, RunStatus runStatus,
                             boolean locked, OffsetDateTime lastSeenAt) {}

    public record MetricView(long deviceId, MetricCode metricCode, BigDecimal value, String unit,
                             OffsetDateTime collectedAt, Quality quality) {}

    public record ControlInput(@NotNull Action action, @NotNull @Pattern(regexp = UUID_PATTERN) String requestId) {}

    public record LockInput(@NotNull Boolean locked, @NotBlank @Size(max = 200) String reason) {}

    public record CommandView(long id, long deviceId, Action action, String requestId, CommandStatus status,
                              String reason, long operatorId, OffsetDateTime createdAt, OffsetDateTime finishedAt) {}

    public record ThresholdInput(@NotNull @SafeId Long plotId, @NotNull MetricCode metricCode,
                                 @JsonProperty(required = true) @Digits(integer = 15, fraction = 9) BigDecimal lowerLimit,
                                 @JsonProperty(required = true) @Digits(integer = 15, fraction = 9) BigDecimal upperLimit,
                                 @NotNull Boolean enabled) {}

    public record ThresholdView(long id, long plotId, MetricCode metricCode, BigDecimal lowerLimit,
                                BigDecimal upperLimit, boolean enabled) {}

    public record AlertView(long id, long plotId, long deviceId, AlertType type, AlertLevel level,
                            AlertStatus status, String message, OffsetDateTime occurredAt,
                            OffsetDateTime acknowledgedAt, OffsetDateTime resolvedAt, OffsetDateTime archivedAt,
                            String resolution) {}

    public record Heartbeat(@NotNull RunStatus runStatus) {}

    public record Sample(@NotNull MetricCode metricCode, @Digits(integer = 15, fraction = 9) BigDecimal value,
                         @NotNull OffsetDateTime collectedAt, @NotNull Quality quality) {}

    public record Receipt(@NotNull Boolean success, @Size(max = 200) String reason) {}
}
