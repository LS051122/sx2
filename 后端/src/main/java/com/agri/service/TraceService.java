package com.agri.service;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import com.agri.mapper.AgriStore;
import com.agri.mapper.TraceDeviceLookup;
import com.agri.security.Actor;
import com.agri.security.RoleCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.mapper.AgriStore.args;
import static com.agri.service.AgricultureService.MAX_ID;

@Service
public class TraceService {
    private static final String HARVEST_FIELDS = "id,batch_no,plot_id,product_name,harvest_date,yield_kg";
    private static final String HARVEST = "SELECT " + HARVEST_FIELDS + " FROM agri_harvest WHERE id=:id";
    private static final String TRACE_FIELDS = "t.id,t.trace_code,t.harvest_id,t.test_report_url,t.description,t.status";
    private static final String TRACE_FROM = " FROM agri_trace t JOIN agri_harvest h ON h.id=t.harvest_id ";
    private static final String TRACE = "SELECT " + TRACE_FIELDS + ",t.creator_id,h.plot_id" + TRACE_FROM + "WHERE t.id=:id";
    private static final TypeReference<Map<String, Object>> SNAPSHOT = new TypeReference<>() {};
    private final AgriStore db;
    private final AgricultureService agriculture;
    private final TraceDeviceLookup deviceLookup;
    private final ObjectMapper json;

    public TraceService(AgriStore db, AgricultureService agriculture, TraceDeviceLookup deviceLookup, ObjectMapper json) {
        this.db = db;
        this.agriculture = agriculture;
        this.deviceLookup = deviceLookup;
        this.json = json;
    }

    public record HarvestInput(@NotBlank @Size(max = 50) String batchNo, @NotNull @Positive @Max(MAX_ID) Long plotId,
                              @NotBlank @Size(max = 50) String productName, @NotNull LocalDate harvestDate,
                              @NotNull @Positive @Digits(integer = 14, fraction = 2) BigDecimal yieldKg) {}

    public record TraceInput(@NotNull @Positive @Max(MAX_ID) Long harvestId,
                            @NotNull List<@NotNull @Positive @Max(MAX_ID) Long> taskIds,
                            @NotNull List<@NotNull @Positive @Max(MAX_ID) Long> deviceIds,
                            @NotBlank @Size(max = 500) String testReportUrl,
                            @NotBlank @Size(max = 1000) String description) {}

    public PageResult<Map<String, Object>> harvests(Actor actor, PageResult.Request page, Long plotId) {
        return db.page(HARVEST_FIELDS, """
                FROM agri_harvest WHERE (:plot IS NULL OR plot_id=:plot)
                AND (LOWER(batch_no) LIKE :keyword ESCAPE '!' OR LOWER(product_name) LIKE :keyword ESCAPE '!')
                """ + AgricultureService.scope(actor, "plot_id"), "id DESC",
                AgricultureService.filter(actor, page, plotId), page);
    }

    public Map<String, Object> harvest(Actor actor, long id) {
        var harvest = db.require(HARVEST, args("id", id), "采收批次不存在");
        actor.requirePlot(number(harvest, "plotId"));
        return harvest;
    }

    @Transactional
    public long createHarvest(Actor actor, HarvestInput input) {
        db.lockWrites();
        agriculture.plot(actor, input.plotId());
        long id = db.insert("""
                INSERT INTO agri_harvest(batch_no,plot_id,product_name,harvest_date,yield_kg)
                VALUES(:batch,:plot,:product,:date,:yield)
                """, harvestArgs(input));
        db.audit(actor.id(), "harvest:create", "harvest", id);
        return id;
    }

    @Transactional
    public void updateHarvest(Actor actor, long id, HarvestInput input) {
        db.lockWrites();
        var previous = harvest(actor, id);
        agriculture.plot(actor, input.plotId());
        if (number(previous, "plotId") != input.plotId() && db.count(
                "SELECT COUNT(*) FROM agri_trace WHERE harvest_id=:id", args("id", id)) > 0) {
            throw ApiException.conflict("已关联溯源的采收批次不能更换地块");
        }
        var params = harvestArgs(input);
        params.put("id", id);
        db.write("""
                UPDATE agri_harvest SET batch_no=:batch,plot_id=:plot,product_name=:product,harvest_date=:date,
                yield_kg=:yield WHERE id=:id
                """, params);
        db.audit(actor.id(), "harvest:update", "harvest", id);
    }

    public PageResult<Map<String, Object>> traces(Actor actor, PageResult.Request page, Long plotId) {
        var result = db.page(TRACE_FIELDS, TRACE_FROM + """
                WHERE (:plot IS NULL OR h.plot_id=:plot) AND (LOWER(t.trace_code) LIKE :keyword ESCAPE '!'
                OR LOWER(h.batch_no) LIKE :keyword ESCAPE '!' OR LOWER(h.product_name) LIKE :keyword ESCAPE '!')
                """ + AgricultureService.scope(actor, "h.plot_id"), "t.id DESC",
                AgricultureService.filter(actor, page, plotId), page);
        result.records().forEach(this::includeLinks);
        return result;
    }

    public Map<String, Object> trace(Actor actor, long id) {
        var trace = visibleTrace(actor, id);
        trace.remove("creatorId");
        trace.remove("plotId");
        return includeLinks(trace);
    }

    @Transactional
    public long createTrace(Actor actor, TraceInput input) {
        db.lockWrites();
        long plot = number(harvest(actor, input.harvestId()), "plotId");
        validateLinks(input, plot);
        var params = traceArgs(input);
        params.put("code", UUID.randomUUID().toString());
        params.put("creator", actor.id());
        long id = db.insert("""
                INSERT INTO agri_trace(trace_code,harvest_id,creator_id,test_report_url,description,status)
                VALUES(:code,:harvest,:creator,:url,:description,'DRAFT')
                """, params);
        replaceLinks(id, input);
        db.audit(actor.id(), "trace:create", "trace", id);
        return id;
    }

    @Transactional
    public void updateTrace(Actor actor, long id, TraceInput input) {
        db.lockWrites();
        var trace = visibleTrace(actor, id);
        if (actor.role() == RoleCode.FARMER && number(trace, "creatorId") != actor.id()) {
            throw ApiException.forbidden();
        }
        requireStatus(trace, "DRAFT");
        long plot = number(harvest(actor, input.harvestId()), "plotId");
        validateLinks(input, plot);
        var params = traceArgs(input);
        params.put("id", id);
        db.write("""
                UPDATE agri_trace SET harvest_id=:harvest,test_report_url=:url,description=:description WHERE id=:id
                """, params);
        replaceLinks(id, input);
        db.audit(actor.id(), "trace:update", "trace", id);
    }

    @Transactional
    public void publish(Actor actor, long id) {
        db.lockWrites();
        var trace = includeLinks(visibleTrace(actor, id));
        requireStatus(trace, "DRAFT");
        long plotId = number(trace, "plotId");
        var harvest = harvest(actor, number(trace, "harvestId"));
        var plot = agriculture.plot(actor, plotId);
        List<String> farmRecords = db.values("""
                SELECT a.type FROM agri_trace_task l JOIN agri_task a ON a.id=l.task_id
                WHERE l.trace_id=:id AND a.status='COMPLETED' AND a.plot_id=:plot ORDER BY a.id
                """, args("id", id, "plot", plotId), String.class);
        List<?> taskIds = (List<?>) trace.get("taskIds");
        if (farmRecords.isEmpty() || farmRecords.size() != taskIds.size()) {
            throw ApiException.conflict("发布前须关联本地块已完成的农事记录");
        }
        List<Long> devices = linkIds(id, "agri_trace_device", "device_id");
        deviceLookup.requireDevicesOnPlot(devices, plotId);
        String environment = environmentSummary(devices, (LocalDate) harvest.get("harvestDate"));
        var snapshot = args("traceCode", trace.get("traceCode"), "productName", harvest.get("productName"),
                "batchNo", harvest.get("batchNo"), "origin", plot.get("location"), "harvestDate", harvest.get("harvestDate"),
                "yieldKg", harvest.get("yieldKg"), "farmRecords", farmRecords.stream().map(TraceService::farmLabel).toList(),
                "testReportUrl", trace.get("testReportUrl"), "environmentSummary", environment);
        db.write("UPDATE agri_trace SET status='PUBLISHED',snapshot=:snapshot WHERE id=:id",
                args("id", id, "snapshot", serialize(snapshot)));
        db.audit(actor.id(), "trace:publish", "trace", id);
    }

    private String environmentSummary(List<Long> devices, LocalDate harvestDay) {
        if (devices.isEmpty()) {
            return "暂无关联的环境设备记录";
        }
        var metrics = db.rows("""
                SELECT metric_code,unit,AVG(metric_value) AS average_value,COUNT(*) AS sample_count
                FROM device_metric WHERE device_id IN (:ids) AND quality='VALID' AND collected_at>=:start AND collected_at<:end
                GROUP BY metric_code,unit ORDER BY metric_code,unit
                """, args("ids", devices, "start", harvestDay.atStartOfDay(), "end", harvestDay.plusDays(1).atStartOfDay()));
        if (metrics.isEmpty()) {
            return "已关联 " + devices.size() + " 个地块监测设备，采收当日暂无有效环境数据";
        }
        return "采收当日有效数据均值：" + String.join("；", metrics.stream().map(metric -> {
            var code = IoTModels.MetricCode.valueOf((String) metric.get("metricCode"));
            var avg = ((BigDecimal) metric.get("averageValue")).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros();
            return code.label + " " + avg.toPlainString() + " " + metric.get("unit") + "（" + metric.get("sampleCount") + " 个样本）";
        }).toList());
    }

    @Transactional
    public void revoke(Actor actor, long id, AgricultureService.ReasonInput input) {
        db.lockWrites();
        requireStatus(visibleTrace(actor, id), "PUBLISHED");
        db.write("UPDATE agri_trace SET status='REVOKED',revoke_reason=:reason WHERE id=:id",
                args("id", id, "reason", input.reason()));
        db.audit(actor.id(), "trace:revoke", "trace", id);
    }

    public Map<String, Object> published(String code) {
        String snapshot = db.values("SELECT snapshot FROM agri_trace WHERE trace_code=:code AND status='PUBLISHED'",
                args("code", code), String.class).stream().findFirst().orElseThrow(() -> ApiException.missing("溯源码不存在"));
        try {
            return json.readValue(snapshot, SNAPSHOT);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Invalid trace publication snapshot", ex);
        }
    }

    private Map<String, Object> visibleTrace(Actor actor, long id) {
        var trace = db.require(TRACE, args("id", id), "溯源档案不存在");
        actor.requirePlot(number(trace, "plotId"));
        return trace;
    }

    private Map<String, Object> includeLinks(Map<String, Object> trace) {
        long id = number(trace, "id");
        trace.put("taskIds", linkIds(id, "agri_trace_task", "task_id"));
        trace.put("deviceIds", linkIds(id, "agri_trace_device", "device_id"));
        return trace;
    }

    private List<Long> linkIds(long id, String table, String column) {
        return db.values("SELECT " + column + " FROM " + table + " WHERE trace_id=:id ORDER BY " + column,
                args("id", id), Long.class);
    }

    private void validateLinks(TraceInput input, long plot) {
        List<Long> tasks = input.taskIds().stream().distinct().toList();
        if (!tasks.isEmpty() && db.count("SELECT COUNT(*) FROM agri_task WHERE id IN (:ids) AND plot_id=:plot",
                args("ids", tasks, "plot", plot)) != tasks.size()) {
            throw ApiException.invalid("关联工单不存在或不属于该地块");
        }
        deviceLookup.requireDevicesOnPlot(input.deviceIds().stream().distinct().toList(), plot);
        try {
            URI url = URI.create(input.testReportUrl());
            if (!List.of("http", "https").contains(url.getScheme()) || url.getHost() == null || url.getUserInfo() != null) {
                throw ApiException.invalid("检测报告需使用有效的 HTTP 或 HTTPS 链接");
            }
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw ApiException.invalid("检测报告链接格式错误");
        }
    }

    private void replaceLinks(long id, TraceInput input) {
        db.write("DELETE FROM agri_trace_task WHERE trace_id=:id", args("id", id));
        db.write("DELETE FROM agri_trace_device WHERE trace_id=:id", args("id", id));
        for (long task : input.taskIds().stream().distinct().toList()) {
            db.write("INSERT INTO agri_trace_task(trace_id,task_id) VALUES(:id,:link)", args("id", id, "link", task));
        }
        for (long device : input.deviceIds().stream().distinct().toList()) {
            db.write("INSERT INTO agri_trace_device(trace_id,device_id) VALUES(:id,:link)", args("id", id, "link", device));
        }
    }

    private String serialize(Map<String, Object> snapshot) {
        try {
            return json.writeValueAsString(snapshot);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot serialize trace publication", ex);
        }
    }

    private static String farmLabel(String type) {
        return switch (AgricultureService.TaskType.valueOf(type)) {
            case IRRIGATION -> "灌溉记录";
            case FERTILIZATION -> "施肥记录";
            case PEST_CONTROL -> "病虫害防治记录";
            case INSPECTION -> "巡检记录";
            case HARVEST -> "采收记录";
        };
    }

    private static void requireStatus(Map<String, Object> trace, String status) {
        if (!status.equals(trace.get("status"))) {
            throw ApiException.conflict("当前溯源状态不允许执行此操作");
        }
    }

    private static long number(Map<String, Object> row, String field) {
        return ((Number) row.get(field)).longValue();
    }

    private static Map<String, Object> harvestArgs(HarvestInput input) {
        return args("batch", input.batchNo(), "plot", input.plotId(), "product", input.productName(),
                "date", input.harvestDate(), "yield", input.yieldKg());
    }

    private static Map<String, Object> traceArgs(TraceInput input) {
        return args("harvest", input.harvestId(), "url", input.testReportUrl(), "description", input.description());
    }
}
