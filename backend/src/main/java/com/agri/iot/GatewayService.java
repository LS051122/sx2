package com.agri.iot;

import com.agri.common.BizException;
import com.agri.common.Times;
import com.agri.data.MetricMapper;
import com.agri.data.Tables.Device;
import com.agri.data.Tables.Metric;
import com.agri.system.Access;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.data.Values.AlertLevel.*;
import static com.agri.data.Values.AlertType.*;
import static com.agri.data.Values.Quality.*;
import static com.agri.data.Values.RoleCode.ADMIN;
import static com.agri.data.Values.RunStatus.FAULT;
import static com.agri.iot.DeviceService.SIMULATOR_SOURCE;
import static com.agri.iot.IotDtos.*;

@Service
@RequiredArgsConstructor
public class GatewayService {
    private final DeviceService deviceService;
    private final MetricMapper metrics;
    private final AlertService alerts;
    private final Access access;
    private final Clock clock;

    @Transactional
    public void heartbeat(long id, Heartbeat input) {
        access.require("device:write", ADMIN);
        var device = deviceService.find(id, true);
        var now = Times.now(clock);
        device.setRunStatus(input.runStatus());
        deviceService.markSeen(device, now);
        alerts.observeFault(device, input.runStatus() == FAULT, now);
    }

    @Transactional
    public void sample(long id, Sample input) {
        access.require("device:write", ADMIN);
        var device = deviceService.find(id, true);
        if (!device.getMetricCodes().contains(input.metricCode())) {
            throw BizException.badRequest("该设备不支持此指标");
        }
        var measured = Times.utc(input.collectedAt());
        var now = Times.now(clock);
        if (measured.isAfter(now) || input.quality() == STALE || (input.quality() == VALID && input.value() == null)) {
            throw BizException.badRequest("采集时间不可在未来，且有效指标必须有值");
        }
        var sameMetric = new QueryWrapper<Metric>().eq("device_id", id).eq("metric_code", input.metricCode());
        if (metrics.exists(sameMetric.clone().eq("collected_at", measured))) {
            return;
        }
        var latest = !metrics.exists(sameMetric.ge("collected_at", measured));
        var metric = new Metric();
        metric.setDeviceId(id);
        metric.setMetricCode(input.metricCode());
        metric.setValue(input.value());
        metric.setCollectedAt(measured);
        metric.setUnit(input.metricCode().getUnit());
        metric.setQuality(input.quality());
        metric.setSource(SIMULATOR_SOURCE);
        metrics.insert(metric);
        if (!measured.isBefore(deviceService.heartbeatCutoff()) &&
                (device.getLastSeenAt() == null || measured.isAfter(device.getLastSeenAt()))) {
            deviceService.markSeen(device, measured);
        }
        if (latest && !measured.isBefore(deviceService.metricCutoff())) {
            observeSample(device, input, measured);
        }
    }

    @Transactional
    public void checkOffline(long id) {
        var device = deviceService.find(id, true);
        var cutoff = deviceService.heartbeatCutoff();
        if (device.getLastSeenAt() != null && !deviceService.online(device, cutoff)) {
            alerts.observeOffline(device, true, Times.now(clock));
        }
    }

    private void observeSample(Device device, Sample input, LocalDateTime now) {
        boolean invalid = input.quality() == INVALID;
        alerts.observe(device, input.metricCode(), SENSOR_INVALID, invalid, WARNING, "传感器指标无效", now);
        if (invalid) {
            return;
        }
        boolean exceeds = alerts.isOutsideThreshold(device.getPlotId(), input.metricCode(), input.value());
        alerts.observe(device, input.metricCode(), ENV_LIMIT, exceeds, WARNING,
                input.metricCode().name() + " 超出阈值", now);
    }
}
