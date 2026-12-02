package com.agri.iot;

import com.agri.common.BizException;
import com.agri.common.EntityLookup;
import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.Times;
import com.agri.data.AlertMapper;
import com.agri.data.ThresholdMapper;
import com.agri.data.Tables.Alert;
import com.agri.data.Tables.Device;
import com.agri.data.Tables.Threshold;
import com.agri.data.Values.AlertLevel;
import com.agri.data.Values.AlertStatus;
import com.agri.data.Values.AlertType;
import com.agri.data.Values.MetricCode;
import com.agri.farm.PlotService;
import com.agri.system.Access;
import com.agri.system.AuditService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.data.Values.AlertLevel.CRITICAL;
import static com.agri.data.Values.AlertLevel.WARNING;
import static com.agri.data.Values.AlertStatus.*;
import static com.agri.data.Values.AlertType.DEVICE_FAULT;
import static com.agri.data.Values.AlertType.DEVICE_OFFLINE;
import static com.agri.data.Values.RoleCode.*;
import static com.agri.iot.IotDtos.*;

@Service
@RequiredArgsConstructor
public class AlertService {
    @RequiredArgsConstructor
    enum Transition {
        ACKNOWLEDGE(NEW, ACKNOWLEDGED, "alert:acknowledge"),
        RESOLVE(ACKNOWLEDGED, RESOLVED, "alert:resolve"),
        ARCHIVE(RESOLVED, ARCHIVED, "alert:archive");

        private final AlertStatus previous;
        private final AlertStatus target;
        private final String operation;
    }

    private final AlertMapper alerts;
    private final ThresholdMapper thresholds;
    private final Access access;
    private final AuditService audit;
    private final PlotService plots;
    private final Clock clock;

    public PageResult<AlertView> page(Paging paging, Long plotId, AlertStatus status, AlertLevel level) {
        var actor = access.require("alert:read", ADMIN, OPS, FARMER, REGULATOR);
        var query = new QueryWrapper<Alert>().eq(status != null, "status", status).eq(level != null, "level", level)
                .like(paging.hasKeyword(), "message", paging.keyword())
                .orderByDesc("occurred_at", "id");
        actor.scope(query, "plot_id", plotId);
        return PageResult.map(alerts.selectPage(paging.page(), query), this::view);
    }

    public AlertView detail(long id) {
        var actor = access.require("alert:read", ADMIN, OPS, FARMER, REGULATOR);
        var alert = find(id, false);
        actor.checkPlot(alert.getPlotId());
        return view(alert);
    }

    @Transactional
    public void transition(long id, Transition action, String resolution) {
        var actor = access.require("alert:handle", ADMIN, OPS);
        var alert = find(id, true);
        var operation = audit.recordOnRollback(actor.id(), action.operation, "ALERT", id);
        actor.checkPlot(alert.getPlotId());
        if (alert.getStatus() == action.target &&
                (action != Transition.RESOLVE || Objects.equals(resolution, alert.getResolution()))) {
            return;
        }
        requireState(alert, action.previous);
        var now = Times.now(clock);
        switch (action) {
            case ACKNOWLEDGE -> alert.setAcknowledgedAt(now);
            case RESOLVE -> {
                alert.setResolvedAt(now);
                alert.setResolution(resolution);
            }
            case ARCHIVE -> {
                if (alert.getRecoveredAt() == null) {
                    throw BizException.conflict("异常尚未恢复，不能归档");
                }
                alert.setArchivedAt(now);
            }
        }
        alert.setStatus(action.target);
        alerts.updateById(alert);
        audit.record(operation);
    }

    public PageResult<ThresholdView> thresholds(Paging paging, Long plotId) {
        var actor = access.require("threshold:manage", ADMIN, OPS);
        var query = new QueryWrapper<Threshold>()
                .like(paging.hasKeyword(), "metric_code", paging.keyword())
                .orderByAsc("id");
        actor.scope(query, "plot_id", plotId);
        return PageResult.map(thresholds.selectPage(paging.page(), query),
                entry -> new ThresholdView(entry.getId(), entry.getPlotId(), entry.getMetricCode(),
                        entry.getLowerLimit(), entry.getUpperLimit(), entry.getEnabled()));
    }

    @Transactional
    public long saveThreshold(Long id, ThresholdInput input) {
        var actor = access.require("threshold:manage", ADMIN, OPS);
        actor.checkPlot(input.plotId());
        plots.find(input.plotId());
        if (!Threshold.validBounds(input.lowerLimit(), input.upperLimit())) {
            throw BizException.badRequest("至少填写一侧阈值，同时填写时下限必须小于上限");
        }
        var threshold = id == null ? new Threshold() : EntityLookup.require(thresholds, id, "阈值", true);
        if (id != null) {
            actor.checkPlot(threshold.getPlotId());
        }
        threshold.setPlotId(input.plotId());
        threshold.setMetricCode(input.metricCode());
        threshold.setLowerLimit(input.lowerLimit());
        threshold.setUpperLimit(input.upperLimit());
        threshold.setEnabled(input.enabled());
        if (id == null) {
            thresholds.insert(threshold);
        } else {
            thresholds.updateById(threshold);
        }
        audit.record(actor.id(), id == null ? "threshold:create" : "threshold:update", "THRESHOLD", threshold.getId());
        return threshold.getId();
    }

    boolean isOutsideThreshold(long plotId, MetricCode code, BigDecimal value) {
        var threshold = thresholds.selectOne(new QueryWrapper<Threshold>()
                .eq("plot_id", plotId).eq("metric_code", code).eq("enabled", true));
        return threshold != null && threshold.excludes(value);
    }

    void observeOffline(Device device, boolean offline, LocalDateTime time) {
        observe(device, null, DEVICE_OFFLINE, offline, WARNING, "设备心跳超时", time);
    }

    void observeFault(Device device, boolean fault, LocalDateTime time) {
        observe(device, null, DEVICE_FAULT, fault, CRITICAL, "设备故障", time);
    }

    // The gateway holds the device row lock while observing events for that device.
    void observe(Device device, MetricCode metricCode, AlertType type, boolean abnormal,
                 AlertLevel level, String message, LocalDateTime time) {
        var query = new QueryWrapper<Alert>().eq("device_id", device.getId()).eq("type", type)
                .isNull("recovered_at").isNull(metricCode == null, "metric_code")
                .eq(metricCode != null, "metric_code", metricCode).last("FOR UPDATE");
        var existing = alerts.selectOne(query);
        if (!abnormal && existing != null) {
            existing.setRecoveredAt(time);
            alerts.updateById(existing);
        }
        if (abnormal && existing == null) {
            var alert = new Alert();
            alert.setDeviceId(device.getId());
            alert.setPlotId(device.getPlotId());
            alert.setMetricCode(metricCode);
            alert.setType(type);
            alert.setLevel(level);
            alert.setMessage(message);
            alert.setStatus(NEW);
            alert.setOccurredAt(time);
            alerts.insert(alert);
        }
    }

    private Alert find(long id, boolean lock) {
        return EntityLookup.require(alerts, id, "告警", lock);
    }

    private void requireState(Alert alert, AlertStatus expected) {
        if (alert.getStatus() != expected) {
            throw BizException.conflict("当前告警状态不允许此操作");
        }
    }

    private AlertView view(Alert alert) {
        return new AlertView(alert.getId(), alert.getPlotId(), alert.getDeviceId(), alert.getType(), alert.getLevel(),
                alert.getStatus(), alert.getMessage(), Times.api(alert.getOccurredAt()), Times.api(alert.getAcknowledgedAt()),
                Times.api(alert.getResolvedAt()), Times.api(alert.getArchivedAt()), alert.getResolution());
    }
}
