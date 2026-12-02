package com.agri.iot;

import com.agri.common.BizException;
import com.agri.common.EntityLookup;
import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.Times;
import com.agri.data.CommandMapper;
import com.agri.data.DeviceMapper;
import com.agri.data.MetricMapper;
import com.agri.data.Tables.Command;
import com.agri.data.Tables.Device;
import com.agri.data.Tables.Metric;
import com.agri.data.Values.DeviceType;
import com.agri.data.Values.MetricCode;
import com.agri.data.Values.OnlineStatus;
import com.agri.farm.PlotService;
import com.agri.system.Access;
import com.agri.system.AuditService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.data.Values.OnlineStatus.*;
import static com.agri.data.Values.DeviceType.SENSOR;
import static com.agri.data.Values.Quality.*;
import static com.agri.data.Values.RoleCode.*;
import static com.agri.data.Values.RunStatus.UNKNOWN;
import static com.agri.iot.IotDtos.*;

@Service
@RequiredArgsConstructor
public class DeviceService {
    static final String SIMULATOR_SOURCE = "SIMULATOR";

    private final DeviceMapper devices;
    private final MetricMapper metrics;
    private final CommandMapper commands;
    private final PlotService plots;
    private final AlertService alerts;
    private final Access access;
    private final AuditService audit;
    private final Clock clock;

    @Value("${agri.heartbeat-timeout}")
    private Duration heartbeatTimeout;

    @Value("${agri.metric-stale-after}")
    private Duration metricStaleAfter;

    public PageResult<DeviceView> page(Paging paging, Long plotId, OnlineStatus status, DeviceType type) {
        var actor = access.require("device:read", ADMIN, OPS, FARMER, REGULATOR);
        var cutoff = heartbeatCutoff();
        var query = new QueryWrapper<Device>().eq(type != null, "type", type)
                .and(paging.hasKeyword(),
                        q -> q.like("name", paging.keyword()).or().like("code", paging.keyword()))
                .orderByAsc("id");
        actor.scope(query, "plot_id", plotId);
        if (status == ONLINE) {
            query.ge("last_seen_at", cutoff);
        } else if (status == OFFLINE) {
            query.and(q -> q.isNull("last_seen_at").or().lt("last_seen_at", cutoff));
        }
        return PageResult.map(devices.selectPage(paging.page(), query), device -> view(device, cutoff));
    }

    public DeviceView detail(long id) {
        return view(readable(id), heartbeatCutoff());
    }

    @Transactional
    public long create(DeviceInput input) {
        var actor = access.require("device:write", ADMIN, OPS);
        actor.checkPlot(input.plotId());
        var device = new Device();
        apply(device, input);
        device.setRunStatus(UNKNOWN);
        device.setLocked(false);
        devices.insert(device);
        audit.record(actor.id(), "device:create", "DEVICE", device.getId());
        return device.getId();
    }

    @Transactional
    public void update(long id, DeviceInput input) {
        var actor = access.require("device:write", ADMIN, OPS);
        var device = find(id, true);
        actor.checkPlot(device.getPlotId());
        actor.checkPlot(input.plotId());
        if ((!Objects.equals(device.getPlotId(), input.plotId()) || device.getType() != input.type()) &&
                (metrics.exists(new QueryWrapper<Metric>().eq("device_id", id)) ||
                        commands.exists(new QueryWrapper<Command>().eq("device_id", id)))) {
            throw BizException.conflict("已有监测或控制记录的设备不能更换地块或类型");
        }
        apply(device, input);
        devices.updateById(device);
        audit.record(actor.id(), "device:update", "DEVICE", id);
    }

    @Transactional
    public void delete(long id) {
        var actor = access.require("device:write", ADMIN, OPS);
        var device = find(id, true);
        actor.checkPlot(device.getPlotId());
        devices.deleteById(id);
        audit.record(actor.id(), "device:delete", "DEVICE", id);
    }

    public List<MetricView> latest(long id) {
        var device = readable(id);
        var cutoff = metricCutoff();
        return metrics.latest(id).stream().filter(metric -> device.getMetricCodes().contains(metric.getMetricCode()))
                .map(metric -> view(metric, metric.getQuality() == VALID && metric.getCollectedAt().isBefore(cutoff)))
                .toList();
    }

    public PageResult<MetricView> history(long id, Paging paging, MetricCode code,
                                         OffsetDateTime start, OffsetDateTime end) {
        readable(id);
        Times.validateRange(start, end);
        var query = new QueryWrapper<Metric>().eq("device_id", id).eq("metric_code", code)
                .ge("collected_at", Times.utc(start)).lt("collected_at", Times.utc(end))
                .orderByAsc("collected_at", "id");
        return PageResult.map(metrics.selectPage(paging.page(), query), metric -> view(metric, false));
    }

    public Device find(long id, boolean lock) {
        return EntityLookup.require(devices, id, "设备", lock);
    }

    // The caller holds the device row lock.
    void markSeen(Device device, LocalDateTime seenAt) {
        device.setLastSeenAt(seenAt);
        device.setLastSource(SIMULATOR_SOURCE);
        devices.updateById(device);
        alerts.observeOffline(device, false, seenAt);
    }

    public LocalDateTime heartbeatCutoff() {
        return Times.now(clock).minus(heartbeatTimeout);
    }

    LocalDateTime metricCutoff() {
        return Times.now(clock).minus(metricStaleAfter);
    }

    List<Long> authorizedIds(Access.Actor actor) {
        var query = new QueryWrapper<Device>().select("id");
        actor.scope(query, "plot_id", null);
        return devices.selectList(query).stream().map(Device::getId).toList();
    }

    public boolean online(Device device, LocalDateTime cutoff) {
        return device.getLastSeenAt() != null && !device.getLastSeenAt().isBefore(cutoff);
    }

    private Device readable(long id) {
        var actor = access.require("device:read", ADMIN, OPS, FARMER, REGULATOR);
        var device = find(id, false);
        actor.checkPlot(device.getPlotId());
        return device;
    }

    private void apply(Device device, DeviceInput input) {
        if (input.type() == SENSOR && input.metricCodes().isEmpty()) {
            throw BizException.badRequest("传感器至少需要一个监测指标");
        }
        plots.find(input.plotId());
        device.setCode(input.code());
        device.setName(input.name());
        device.setPlotId(input.plotId());
        device.setType(input.type());
        device.setMetricCodes(input.metricCodes().stream().distinct().toList());
    }

    private DeviceView view(Device device, LocalDateTime cutoff) {
        var online = online(device, cutoff);
        return new DeviceView(device.getId(), device.getCode(), device.getName(), device.getPlotId(), device.getType(),
                device.getMetricCodes(), online ? ONLINE : OFFLINE, online ? device.getRunStatus() : UNKNOWN,
                device.getLocked(), Times.api(device.getLastSeenAt()));
    }

    private MetricView view(Metric metric, boolean stale) {
        return new MetricView(metric.getDeviceId(), metric.getMetricCode(), metric.getValue(), metric.getUnit(),
                Times.api(metric.getCollectedAt()), stale ? STALE : metric.getQuality());
    }
}
