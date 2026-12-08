package com.agri.service;

import com.agri.mapper.AgriStore;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import static com.agri.service.IoTModels.*;

@Component
public class IoTScheduler {
    private final AgriStore db;
    private final DeviceService devices;
    private final ControlService controls;
    private final boolean simulator;

    public IoTScheduler(AgriStore db, DeviceService devices, ControlService controls,
                        @Value("${app.iot.simulator}") boolean simulator) {
        this.db = db;
        this.devices = devices;
        this.controls = controls;
        this.simulator = simulator;
    }

    @Scheduled(fixedDelay = 1000, initialDelay = 1000)
    void commands() {
        controls.expire();
        if (simulator) {
            for (var device : demoDevices()) {
                String code = (String) device.get("code");
                for (var command : controls.claim(code)) {
                    controls.receipt(code, ((Number) command.get("id")).longValue(), new Receipt(true, null));
                }
            }
        }
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 5000)
    void offline() {
        devices.detectOffline();
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 1000)
    void collect() {
        if (!simulator) {
            return;
        }
        var collected = AgriStore.now().atOffset(AgriStore.CHINA);
        for (var device : demoDevices()) {
            var readings = DeviceService.metricCodes(device).stream().map(metric ->
                    new Reading(metric, BigDecimal.valueOf(metric.demoValue), collected, true)).toList();
            var state = RunStatus.valueOf((String) device.get("runStatus"));
            if (state == RunStatus.UNKNOWN && !"SENSOR".equals(device.get("type"))) {
                state = RunStatus.STOPPED;
            }
            devices.telemetry((String) device.get("code"), new Telemetry(state, readings));
        }
    }

    private java.util.List<Map<String, Object>> demoDevices() {
        return db.rows("SELECT code,type,run_status,metric_codes FROM device WHERE code LIKE 'SIM-%'", Map.of());
    }
}
