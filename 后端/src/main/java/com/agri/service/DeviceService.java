package com.agri.service;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import com.agri.mapper.AgriStore;
import com.agri.security.Actor;
import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.mapper.AgriStore.args;
import static com.agri.service.AgricultureService.filter;
import static com.agri.service.AgricultureService.scope;
import static com.agri.service.IoTModels.*;

@Service
public class DeviceService {
    private static final String DEVICE_COLUMNS = """
            id,code,name,plot_id,type,metric_codes,run_status,locked,last_seen_at,
            CASE WHEN last_seen_at > :cutoff THEN 'ONLINE' ELSE 'OFFLINE' END AS online_status
            """;
    private static final String METRIC_COLUMNS = """
            device_id,metric_code,metric_value AS `value`,unit,collected_at,quality
            """;
    private final AgriStore db;
    private final AgricultureService agriculture;
    private final AlertService alerts;

    public DeviceService(AgriStore db, AgricultureService agriculture, AlertService alerts) {
        this.db = db;
        this.agriculture = agriculture;
        this.alerts = alerts;
    }

    public PageResult<Map<String, Object>> devices(Actor actor, PageResult.Request page, Long plot, DeviceType type,
                                                    OnlineStatus status) {
        var params = filter(actor, page, plot);
        params.put("cutoff", AgriStore.now().minusSeconds(ONLINE_SECONDS));
        params.put("type", type == null ? null : type.name());
        String onlineFilter = switch (status == null ? "" : status.name()) {
            case "ONLINE" -> " AND last_seen_at > :cutoff";
            case "OFFLINE" -> " AND (last_seen_at IS NULL OR last_seen_at <= :cutoff)";
            default -> "";
        };
        var result = db.page(DEVICE_COLUMNS, """
                FROM device WHERE (:plot IS NULL OR plot_id=:plot) AND (:type IS NULL OR type=:type)
                AND (LOWER(name) LIKE :keyword ESCAPE '!' OR LOWER(code) LIKE :keyword ESCAPE '!')
                """ + onlineFilter + scope(actor, "plot_id"), "id DESC", params, page);
        result.records().forEach(DeviceService::decode);
        return result;
    }

    public Map<String, Object> device(Actor actor, long id) {
        var row = decode(db.require("SELECT " + DEVICE_COLUMNS + " FROM device WHERE id=:id",
                args("id", id, "cutoff", AgriStore.now().minusSeconds(ONLINE_SECONDS)), "设备不存在"));
        actor.requirePlot(plotId(row));
        return row;
    }

    @Transactional
    public long save(Actor actor, Long id, DeviceInput input) {
        db.lockWrites();
        agriculture.plot(actor, input.plotId());
        if (new HashSet<>(input.metricCodes()).size() != input.metricCodes().size()
                || (input.type() == DeviceType.SENSOR && input.metricCodes().isEmpty())) {
            throw ApiException.invalid("传感器须配置指标，且指标不得重复");
        }
        String codes = String.join(",", input.metricCodes().stream().map(Enum::name).toList());
        var params = args("id", id, "code", input.code().strip(), "name", input.name().strip(),
                "plot", input.plotId(), "type", input.type().name(), "metrics", codes);
        if (id == null) {
            id = db.insert("""
                    INSERT INTO device(code,name,plot_id,type,metric_codes) VALUES(:code,:name,:plot,:type,:metrics)
                    """, params);
        } else {
            var previous = device(actor, id);
            boolean identityChanged = plotId(previous) != input.plotId() || !previous.get("code").equals(params.get("code"))
                    || !previous.get("type").equals(params.get("type"));
            if (identityChanged) {
                requireUnused(id);
            }
            db.write("""
                    UPDATE device SET code=:code,name=:name,plot_id=:plot,type=:type,metric_codes=:metrics
                    """ + (identityChanged ? ",last_seen_at=NULL,run_status='UNKNOWN'" : "") + " WHERE id=:id", params);
            for (Object oldMetric : (List<?>) previous.get("metricCodes")) {
                if (!input.metricCodes().contains(oldMetric)) {
                    for (AlertType type : List.of(AlertType.ENV_LIMIT, AlertType.SENSOR_INVALID)) {
                        alerts.event(id, plotId(previous), type, (MetricCode) oldMetric, AlertLevel.WARNING, false, "");
                    }
                }
            }
        }
        db.audit(actor.id(), params.get("id") == null ? "device:create" : "device:update", "device", id);
        return id;
    }

    @Transactional
    public void delete(Actor actor, long id) {
        db.lockWrites();
        device(actor, id);
        requireUnused(id);
        db.write("DELETE FROM device WHERE id=:id", args("id", id));
        db.audit(actor.id(), "device:delete", "device", id);
    }

    @Transactional
    public void lock(Actor actor, long id, LockInput input) {
        db.lockWrites();
        device(actor, id);
        db.write("UPDATE device SET locked=:locked,lock_reason=:reason WHERE id=:id",
                args("id", id, "locked", input.locked(), "reason", input.reason()));
        if (input.locked()) {
            db.write("""
                    UPDATE control_command SET status='FAILED',reason='设备已安全锁定',finished_at=:now
                    WHERE device_id=:id AND status='PENDING' AND dispatched_at IS NULL
                    """, args("id", id, "now", AgriStore.now()));
        }
        db.audit(actor.id(), input.locked() ? "device:lock" : "device:unlock", "device", id);
    }

    public List<Map<String, Object>> latest(Actor actor, long id) {
        device(actor, id);
        return db.rows("""
                SELECT m.device_id,m.metric_code,m.metric_value AS `value`,m.unit,m.collected_at,
                    CASE WHEN m.quality='VALID' AND m.collected_at <= :cutoff THEN 'STALE' ELSE m.quality END AS quality
                FROM device_metric m JOIN device d ON d.id=m.device_id
                WHERE m.device_id=:id AND CONCAT(',',d.metric_codes,',') LIKE CONCAT('%,',m.metric_code,',%')
                AND m.collected_at=(SELECT MAX(t.collected_at) FROM device_metric t
                    WHERE t.device_id=m.device_id AND t.metric_code=m.metric_code)
                ORDER BY m.metric_code
                """, args("id", id, "cutoff", AgriStore.now().minusSeconds(ONLINE_SECONDS)));
    }

    public PageResult<Map<String, Object>> history(Actor actor, long id, MetricCode metric, Window window,
                                                    PageResult.Request page) {
        device(actor, id);
        return db.page(METRIC_COLUMNS, """
                FROM device_metric WHERE device_id=:id AND metric_code=:metric AND collected_at>=:start AND collected_at<:end
                """, "collected_at ASC", args("id", id, "metric", metric.name(),
                "start", window.start(), "end", window.end()), page);
    }

    @Transactional
    public void telemetry(String code, Telemetry telemetry) {
        db.lockWrites();
        var device = db.require("SELECT id,plot_id,metric_codes FROM device WHERE code=:code",
                args("code", code), "设备不存在");
        long id = ((Number) device.get("id")).longValue();
        long plot = plotId(device);
        var supported = metricCodes(device);
        var now = AgriStore.now();
        for (Reading reading : telemetry.readings().stream().sorted(Comparator.comparing(Reading::collectedAt)).toList()) {
            MetricCode metric = reading.metricCode();
            var collected = local(reading.collectedAt()).truncatedTo(ChronoUnit.MICROS);
            if (!supported.contains(metric) || collected.isAfter(now)) {
                throw ApiException.invalid("采集指标未配置或采集时间晚于当前时间");
            }
            BigDecimal value = reading.valid() && metric.valid(reading.value()) ? reading.value() : null;
            var params = args("id", id, "metric", metric.name(), "value", value, "unit", metric.unit,
                    "quality", value == null ? "INVALID" : "VALID", "collected", collected);
            String history = " FROM device_metric WHERE device_id=:id AND metric_code=:metric";
            var previous = db.optional("SELECT metric_value,quality" + history + " AND collected_at=:collected", params);
            if (previous.isPresent()) {
                BigDecimal old = (BigDecimal) previous.get().get("metricValue");
                if (!previous.get().get("quality").equals(params.get("quality"))
                        || (old == null ? value != null : value == null || old.compareTo(value) != 0)) {
                    throw ApiException.conflict("相同采集时间已写入其他数值");
                }
                continue;
            }
            boolean latest = db.count("SELECT COUNT(*)" + history + " AND collected_at>:collected", params) == 0;
            db.write("""
                    INSERT INTO device_metric(device_id,metric_code,metric_value,unit,quality,collected_at)
                    VALUES(:id,:metric,:value,:unit,:quality,:collected)
                    """, params);
            if (latest && collected.isAfter(now.minusSeconds(ONLINE_SECONDS))) {
                alerts.checkReading(id, plot, metric, value);
            }
        }
        db.write("UPDATE device SET last_seen_at=:now,run_status=:status WHERE id=:id",
                args("id", id, "now", now, "status", telemetry.runStatus().name()));
        alerts.event(id, plot, AlertType.DEVICE_OFFLINE, null, AlertLevel.WARNING, false, "");
        alerts.event(id, plot, AlertType.DEVICE_FAULT, null, AlertLevel.CRITICAL,
                telemetry.runStatus() == RunStatus.FAULT, code + "报告故障");
    }

    @Transactional
    public void detectOffline() {
        db.lockWrites();
        for (var device : db.rows("""
                SELECT id,plot_id,code FROM device WHERE last_seen_at<=:cutoff
                """, args("cutoff", AgriStore.now().minusSeconds(ONLINE_SECONDS)))) {
            alerts.event(((Number) device.get("id")).longValue(), plotId(device), AlertType.DEVICE_OFFLINE, null,
                    AlertLevel.WARNING, true, device.get("code") + "心跳超时");
        }
    }

    private void requireUnused(long id) {
        for (String table : List.of("device_metric", "control_command", "alert", "agri_trace_device")) {
            if (db.count("SELECT COUNT(*) FROM " + table + " WHERE device_id=:id", args("id", id)) > 0) {
                throw ApiException.conflict("设备已有历史记录或溯源引用");
            }
        }
    }

    static long plotId(Map<String, Object> device) {
        return ((Number) device.get("plotId")).longValue();
    }

    static List<MetricCode> metricCodes(Map<String, Object> device) {
        return Arrays.stream(Objects.toString(device.get("metricCodes"), "").split(","))
                .filter(code -> !code.isEmpty()).map(MetricCode::valueOf).toList();
    }

    private static Map<String, Object> decode(Map<String, Object> row) {
        row.put("metricCodes", metricCodes(row));
        return row;
    }
}
