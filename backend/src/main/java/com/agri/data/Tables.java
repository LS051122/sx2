package com.agri.data;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

import static com.agri.data.Values.*;

public final class Tables {
    private Tables() {}

    @Getter
    @Setter
    @TableName(value = "sys_user")
    public static class User {
        @TableId(type = IdType.AUTO)
        private Long id;
        private String username;
        private String realName;
        private Long roleId;
        private Boolean enabled;
        private String passwordHash;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    @TableName(value = "sys_role")
    public static class Role {
        @TableId(type = IdType.AUTO)
        private Long id;
        private String name;
        private RoleCode code;
    }

    @Getter
    @Setter
    @TableName(value = "sys_permission")
    public static class Permission {
        @TableId(type = IdType.INPUT)
        private String code;
        private String name;
        private PermissionType type;
        private String parentCode;
    }

    @Getter
    @Setter
    @TableName(value = "plot")
    public static class Plot {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long parkId;
        private String name;
        private String cropType;
        private BigDecimal area;
        private String location;
        @TableField(updateStrategy = FieldStrategy.ALWAYS)
        private BigDecimal longitude;
        @TableField(updateStrategy = FieldStrategy.ALWAYS)
        private BigDecimal latitude;
        private Long farmerId;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Getter
    @Setter
    @TableName(value = "device", autoResultMap = true)
    public static class Device {
        @TableId(type = IdType.AUTO)
        private Long id;
        private String code;
        private String name;
        private Long plotId;
        private DeviceType type;
        @TableField(typeHandler = JacksonTypeHandler.class)
        private List<MetricCode> metricCodes;
        private RunStatus runStatus;
        private Boolean locked;
        private String lockReason;
        private LocalDateTime lastSeenAt;
        private String lastSource;
    }

    @Getter
    @Setter
    @TableName(value = "device_metric")
    public static class Metric {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long deviceId;
        private MetricCode metricCode;
        private BigDecimal value;
        private String unit;
        private LocalDateTime collectedAt;
        private Quality quality;
        private String source;
    }

    @Getter
    @Setter
    @TableName(value = "control_command")
    public static class Command {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long deviceId;
        private Action action;
        private String requestId;
        private CommandStatus status;
        private String reason;
        private Long operatorId;
        private LocalDateTime createdAt;
        private LocalDateTime finishedAt;
        private String receiptSource;
    }

    @Getter
    @Setter
    @TableName(value = "farm_task")
    public static class Task {
        @TableId(type = IdType.AUTO)
        private Long id;
        private String title;
        private Long plotId;
        private TaskType type;
        private LocalDateTime plannedStart;
        private LocalDateTime plannedEnd;
        private String description;
        private TaskStatus status;
        private Long assigneeId;
        private LocalDateTime actualStart;
        private LocalDateTime actualEnd;
        private BigDecimal workHours;
        private String result;
        private String cancelReason;
    }

    @Getter
    @Setter
    @TableName(value = "alert")
    public static class Alert {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long plotId;
        private Long deviceId;
        private MetricCode metricCode;
        private AlertType type;
        private AlertLevel level;
        private AlertStatus status;
        private String message;
        private LocalDateTime occurredAt;
        private LocalDateTime recoveredAt;
        private LocalDateTime acknowledgedAt;
        private LocalDateTime resolvedAt;
        private LocalDateTime archivedAt;
        private String resolution;
    }

    @Getter
    @Setter
    @TableName(value = "alert_threshold")
    public static class Threshold {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long plotId;
        private MetricCode metricCode;
        @TableField(updateStrategy = FieldStrategy.ALWAYS)
        private BigDecimal lowerLimit;
        @TableField(updateStrategy = FieldStrategy.ALWAYS)
        private BigDecimal upperLimit;
        private Boolean enabled;

        public static boolean validBounds(BigDecimal lower, BigDecimal upper) {
            return (lower != null || upper != null) &&
                    (lower == null || upper == null || lower.compareTo(upper) < 0);
        }

        public boolean excludes(BigDecimal value) {
            return validBounds(lowerLimit, upperLimit) &&
                    ((lowerLimit != null && value.compareTo(lowerLimit) < 0) ||
                     (upperLimit != null && value.compareTo(upperLimit) > 0));
        }
    }

    @Getter
    @Setter
    @TableName(value = "audit_log")
    public static class Audit {
        @TableId(type = IdType.AUTO)
        private Long id;
        private Long operatorId;
        private String operation;
        private String targetType;
        private Long targetId;
        private AuditResult result;
        private LocalDateTime createdAt;
    }
}
