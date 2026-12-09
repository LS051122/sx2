package com.agri.service;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import com.agri.mapper.AgriStore;
import com.agri.security.Actor;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.mapper.AgriStore.args;
import static com.agri.service.AgricultureService.filter;
import static com.agri.service.AgricultureService.scope;
import static com.agri.service.IoTModels.*;

@Service
public class AlertService {
    static final String ACTIVE = "status IN ('NEW','ACKNOWLEDGED')";
    private static final String ALERT_COLUMNS = """
            id,plot_id,device_id,type,level,status,message,occurred_at,acknowledged_at,resolved_at,archived_at,resolution
            """;
    private static final String THRESHOLD_COLUMNS = "id,plot_id,metric_code,lower_limit,upper_limit,enabled";
    private final AgriStore db;
    private final AgricultureService agriculture;

    public AlertService(AgriStore db, AgricultureService agriculture) {
        this.db = db;
        this.agriculture = agriculture;
    }

    public PageResult<Map<String, Object>> alerts(Actor actor, PageResult.Request page, Long plot, AlertStatus status,
                                                   AlertLevel level) {
        var params = filter(actor, page, plot);
        params.put("status", status == null ? null : status.name());
        params.put("level", level == null ? null : level.name());
        return db.page(ALERT_COLUMNS, """
                FROM alert WHERE (:plot IS NULL OR plot_id=:plot) AND (:status IS NULL OR status=:status)
                AND (:level IS NULL OR level=:level) AND LOWER(message) LIKE :keyword ESCAPE '!'
                """ + scope(actor, "plot_id"), "occurred_at DESC,id DESC", params, page);
    }

    public Map<String, Object> alert(Actor actor, long id) {
        var row = db.require("SELECT " + ALERT_COLUMNS + " FROM alert WHERE id=:id", args("id", id), "告警不存在");
        actor.requirePlot(((Number) row.get("plotId")).longValue());
        return row;
    }

    @Transactional
    public void transition(Actor actor, long id, AlertStatus target, String reason) {
        db.lockWrites();
        var row = alert(actor, id);
        var current = AlertStatus.valueOf((String) row.get("status"));
        if (current == target && (target != AlertStatus.RESOLVED || reason.equals(row.get("resolution")))) {
            return;
        }
        if (target.ordinal() != current.ordinal() + 1) {
            throw ApiException.conflict("告警当前状态不允许此操作");
        }
        String update = switch (target) {
            case ACKNOWLEDGED -> "acknowledged_at=:now";
            case RESOLVED -> "resolved_at=:now,resolution=:reason";
            case ARCHIVED -> "archived_at=:now";
            case NEW -> throw ApiException.conflict("不能将告警恢复为新建");
        };
        var params = args("id", id, "now", AgriStore.now(), "status", target.name(), "reason", reason, "actor", actor.id());
        db.write("UPDATE alert SET status=:status," + update + " WHERE id=:id", params);
        db.write("""
                INSERT INTO alert_action(alert_id,operator_id,action,content,created_at)
                VALUES(:id,:actor,:status,:reason,:now)
                """, params);
        db.audit(actor.id(), "alert:" + target.name().toLowerCase(java.util.Locale.ROOT), "alert", id);
    }

    public PageResult<Map<String, Object>> thresholds(Actor actor, PageResult.Request page, Long plot) {
        return db.page(THRESHOLD_COLUMNS, """
                FROM alert_threshold WHERE (:plot IS NULL OR plot_id=:plot)
                AND LOWER(metric_code) LIKE :keyword ESCAPE '!'
                """ + scope(actor, "plot_id"), "id DESC", filter(actor, page, plot), page);
    }

    @Transactional
    public long saveThreshold(Actor actor, Long id, ThresholdInput input) {
        db.lockWrites();
        agriculture.plot(actor, input.plotId());
        BigDecimal lower = input.lowerLimit();
        BigDecimal upper = input.upperLimit();
        if ((lower == null && upper == null) || (lower != null && upper != null && lower.compareTo(upper) >= 0)) {
            throw ApiException.invalid("至少填写一个限值，且下限必须小于上限");
        }
        var params = args("id", id, "plot", input.plotId(), "metric", input.metricCode().name(),
                "lower", lower, "upper", upper, "enabled", input.enabled());
        if (id == null) {
            id = db.insert("""
                    INSERT INTO alert_threshold(plot_id,metric_code,lower_limit,upper_limit,enabled)
                    VALUES(:plot,:metric,:lower,:upper,:enabled)
                    """, params);
        } else {
            var previous = db.require("SELECT " + THRESHOLD_COLUMNS + " FROM alert_threshold WHERE id=:id",
                    params, "阈值不存在");
            actor.requirePlot(((Number) previous.get("plotId")).longValue());
            db.write("""
                    UPDATE alert_threshold SET plot_id=:plot,metric_code=:metric,lower_limit=:lower,upper_limit=:upper,
                    enabled=:enabled WHERE id=:id
                    """, params);
            if (!input.enabled() || !previous.get("plotId").equals(input.plotId())
                    || !previous.get("metricCode").equals(input.metricCode().name())) {
                db.write("""
                        UPDATE alert SET recovered_at=:now,event_key=NULL
                        WHERE plot_id=:plot AND type='ENV_LIMIT' AND event_key LIKE :suffix
                        """, args("now", AgriStore.now(), "plot", previous.get("plotId"),
                        "suffix", "%:" + previous.get("metricCode")));
            }
        }
        db.audit(actor.id(), "alert:threshold", "alert_threshold", id);
        return id;
    }

    void checkReading(long device, long plot, MetricCode metric, BigDecimal value) {
        event(device, plot, AlertType.SENSOR_INVALID, metric, AlertLevel.WARNING, value == null,
                metric.label + "采集值异常");
        if (value == null) {
            return;
        }
        var threshold = db.optional("""
                SELECT lower_limit,upper_limit FROM alert_threshold
                WHERE plot_id=:plot AND metric_code=:metric AND enabled=TRUE
                """, args("plot", plot, "metric", metric.name()));
        boolean exceeded = threshold.map(row -> {
            BigDecimal lower = (BigDecimal) row.get("lowerLimit");
            BigDecimal upper = (BigDecimal) row.get("upperLimit");
            return (lower != null && value.compareTo(lower) < 0) || (upper != null && value.compareTo(upper) > 0);
        }).orElse(false);
        event(device, plot, AlertType.ENV_LIMIT, metric, AlertLevel.WARNING, exceeded, metric.label + "超出地块阈值");
    }

    void event(long device, long plot, AlertType type, MetricCode metric, AlertLevel level, boolean abnormal, String message) {
        String key = device + ":" + type.name() + ":" + (metric == null ? "" : metric.name());
        var params = args("key", key, "now", AgriStore.now(), "plot", plot, "device", device,
                "type", type.name(), "level", level.name(), "message", message);
        if (!abnormal) {
            db.write("UPDATE alert SET recovered_at=:now,event_key=NULL WHERE event_key=:key", params);
        } else if (db.count("SELECT COUNT(*) FROM alert WHERE event_key=:key", params) == 0) {
            db.write("""
                    INSERT INTO alert(plot_id,device_id,type,level,status,message,event_key,occurred_at)
                    VALUES(:plot,:device,:type,:level,'NEW',:message,:key,:now)
                    """, params);
        }
    }
}
