package com.agri.data;

import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

public final class Values {
    private Values() {}

    public enum RoleCode { ADMIN, OPS, FARMER, REGULATOR }
    public enum PermissionType { MENU, BUTTON }
    public enum PlotStatus { NORMAL, ALERT }
    public enum DeviceType { SENSOR, PUMP, FAN, CURTAIN, LIGHT }
    public enum OnlineStatus { ONLINE, OFFLINE }
    public enum RunStatus { RUNNING, STOPPED, FAULT, UNKNOWN }

    @Getter
    @RequiredArgsConstructor
    public enum MetricCode {
        AIR_TEMP("℃"), AIR_HUMIDITY("%"), SOIL_MOISTURE("%"), WATER_PH("pH");

        private final String unit;
    }

    public enum Quality { VALID, INVALID, STALE }
    public enum Action { START, STOP }
    public enum CommandStatus { PENDING, SUCCESS, FAILED, TIMEOUT }
    public enum TaskType { IRRIGATION, FERTILIZATION, PEST_CONTROL, INSPECTION, HARVEST }
    public enum TaskStatus { DRAFT, ASSIGNED, IN_PROGRESS, COMPLETED, CANCELLED }
    public enum AlertType { SENSOR_INVALID, DEVICE_FAULT, ENV_LIMIT, DEVICE_OFFLINE }
    public enum AlertLevel { INFO, WARNING, CRITICAL }
    public enum AlertStatus {
        NEW, ACKNOWLEDGED, RESOLVED, ARCHIVED;

        public static final Set<AlertStatus> ACTIVE = Set.of(NEW, ACKNOWLEDGED);
    }
    public enum AuditResult { SUCCESS, FAILED }
}
