package com.agri.dashboard;

import com.agri.common.Times;
import com.agri.data.AlertMapper;
import com.agri.data.DeviceMapper;
import com.agri.data.MetricMapper;
import com.agri.data.PlotMapper;
import com.agri.data.TaskMapper;
import com.agri.data.Tables.Alert;
import com.agri.data.Tables.Device;
import com.agri.data.Tables.Plot;
import com.agri.data.Tables.Task;
import com.agri.data.Values.MetricCode;
import com.agri.iot.DeviceService;
import com.agri.system.Access;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.data.Values.AlertStatus.ACTIVE;
import static com.agri.data.Values.RoleCode.*;
import static com.agri.data.Values.TaskStatus.COMPLETED;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final PlotMapper plots;
    private final DeviceMapper devices;
    private final TaskMapper tasks;
    private final AlertMapper alerts;
    private final MetricMapper metrics;
    private final DeviceService deviceService;
    private final Access access;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Summary summary(Long plotId) {
        var actor = access.require("dashboard:read", ADMIN, OPS, FARMER, REGULATOR);
        var plotQuery = new QueryWrapper<Plot>().select("COUNT(DISTINCT park_id) AS park_count",
                "COALESCE(SUM(area), 0) AS plot_area");
        actor.scope(plotQuery, "id", plotId);
        var totals = plots.selectMaps(plotQuery).get(0);

        var deviceQuery = new QueryWrapper<Device>().ge("last_seen_at", deviceService.heartbeatCutoff());
        actor.scope(deviceQuery, "plot_id", plotId);
        var alertQuery = new QueryWrapper<Alert>().in("status", ACTIVE);
        actor.scope(alertQuery, "plot_id", plotId);
        var taskQuery = new QueryWrapper<Task>().eq(actor.farmer(), "assignee_id", actor.id());
        actor.scope(taskQuery, "plot_id", plotId);

        return new Summary(((Number) totals.get("park_count")).longValue(), (BigDecimal) totals.get("plot_area"),
                devices.selectCount(deviceQuery), alerts.selectCount(alertQuery), BigDecimal.ZERO,
                tasks.selectCount(taskQuery), tasks.selectCount(taskQuery.eq("status", COMPLETED)));
    }

    public List<TrendPoint> trend(Long plotId, MetricCode metric, OffsetDateTime start, OffsetDateTime end) {
        var actor = access.require("dashboard:read", ADMIN, OPS, FARMER, REGULATOR);
        actor.checkPlot(plotId);
        Times.validateRange(start, end);
        if (!actor.hasPlotAccess()) {
            return List.of();
        }
        var scope = plotId == null ? actor.plotScope() : null;
        return metrics.trend(metric, Times.utc(start), Times.utc(end), plotId, scope).stream()
                .map(sample -> new TrendPoint(Times.api(sample.collectedAt()), sample.value())).toList();
    }

    public record Summary(long parkCount, BigDecimal plotArea, long onlineDevices, long activeAlerts,
                          BigDecimal totalYield, long taskTotal, long taskCompleted) {}

    public record TrendPoint(OffsetDateTime time, BigDecimal value) {}
}
