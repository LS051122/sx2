package com.agri.service;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import com.agri.mapper.AgriStore;
import com.agri.security.Actor;
import com.agri.security.RoleCode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import static com.agri.mapper.AgriStore.args;
import static com.agri.service.AgricultureService.filter;
import static com.agri.service.AgricultureService.scope;
import static com.agri.service.IoTModels.*;

@Service
public class ReportingService {
    private static final PageResult.Request FILTER_ONLY = new PageResult.Request(1, 10, null);
    private static final int EXPORT_LIMIT = 10_000;
    private static final String METRIC_CATALOG = Stream.of(MetricCode.values())
            .map(code -> "SELECT '" + code.name() + "' AS metric_code,'" + code.unit + "' AS unit")
            .collect(Collectors.joining(" UNION ALL "));
    private static final String REPORT_COLUMNS = """
            d.plot_id,d.id AS device_id,c.metric_code,c.unit,COUNT(m.id) AS count,
            MIN(m.metric_value) AS min,MAX(m.metric_value) AS max,AVG(m.metric_value) AS avg
            """;
    private static final String REPORT_FROM = """
            FROM device d JOIN (%s) c ON (
                CONCAT(',',d.metric_codes,',') LIKE CONCAT('%%,',c.metric_code,',%%')
                OR EXISTS (SELECT 1 FROM device_metric h WHERE h.device_id=d.id AND h.metric_code=c.metric_code
                    AND h.collected_at>=:start AND h.collected_at<:end)
            )
            LEFT JOIN device_metric m ON m.device_id=d.id AND m.metric_code=c.metric_code AND m.quality='VALID'
                AND m.collected_at>=:start AND m.collected_at<:end
            WHERE (:plot IS NULL OR d.plot_id=:plot)
            """.formatted(METRIC_CATALOG);
    private static final String REPORT_GROUP = " GROUP BY d.plot_id,d.id,c.metric_code,c.unit";
    private static final String REPORT_ORDER = " ORDER BY d.plot_id,d.id,c.metric_code";
    private final AgriStore db;

    public ReportingService(AgriStore db) {
        this.db = db;
    }

    public record Summary(long parkCount, BigDecimal plotArea, long onlineDevices, long activeAlerts, BigDecimal totalYield,
                          long taskTotal, long taskCompleted) {}
    public record TrendPoint(OffsetDateTime time, BigDecimal value) {}

    public Summary summary(Actor actor, Long plot) {
        var params = filter(actor, FILTER_ONLY, plot);
        params.put("cutoff", AgriStore.now().minusSeconds(ONLINE_SECONDS));
        String plotFilter = " WHERE (:plot IS NULL OR id=:plot)" + scope(actor, "id");
        String related = " WHERE (:plot IS NULL OR plot_id=:plot)" + scope(actor, "plot_id");
        String tasks = related + (actor.role() == RoleCode.FARMER ? " AND assignee_id=:actor" : "");
        var plots = db.require("SELECT COUNT(*) AS plot_count,COALESCE(SUM(area),0) AS area FROM agri_plot" + plotFilter,
                params, "无法统计地块");
        return new Summary(((Number) plots.get("plotCount")).longValue() > 0 ? 1 : 0, (BigDecimal) plots.get("area"),
                db.count("SELECT COUNT(*) FROM device" + related + " AND last_seen_at>:cutoff", params),
                db.count("SELECT COUNT(*) FROM alert" + related + " AND " + AlertService.ACTIVE, params),
                db.values("SELECT COALESCE(SUM(yield_kg),0) FROM agri_harvest" + related, params, BigDecimal.class).get(0),
                db.count("SELECT COUNT(*) FROM agri_task" + tasks, params),
                db.count("SELECT COUNT(*) FROM agri_task" + tasks + " AND status='COMPLETED'", params));
    }

    public List<TrendPoint> trends(Actor actor, Long plot, MetricCode metric, Window window) {
        var params = reportArgs(actor, plot, window);
        params.put("metric", metric.name());
        var rows = db.rows("""
                SELECT CAST(m.collected_at AS DATE) AS sample_day,EXTRACT(HOUR FROM m.collected_at) AS sample_hour,
                    AVG(m.metric_value) AS average_value
                FROM device_metric m JOIN device d ON d.id=m.device_id
                WHERE (:plot IS NULL OR d.plot_id=:plot) AND m.metric_code=:metric AND m.quality='VALID'
                    AND m.collected_at>=:start AND m.collected_at<:end
                """ + scope(actor, "d.plot_id") + """
                GROUP BY CAST(m.collected_at AS DATE),EXTRACT(HOUR FROM m.collected_at)
                ORDER BY sample_day,sample_hour
                """, params);
        var byHour = new java.util.HashMap<java.time.LocalDateTime, BigDecimal>();
        for (var row : rows) {
            byHour.put(((LocalDate) row.get("sampleDay")).atTime(((Number) row.get("sampleHour")).intValue(), 0),
                    (BigDecimal) row.get("averageValue"));
        }
        var result = new ArrayList<TrendPoint>();
        for (var hour = window.start().truncatedTo(java.time.temporal.ChronoUnit.HOURS);
             hour.isBefore(window.end()); hour = hour.plusHours(1)) {
            result.add(new TrendPoint((hour.isBefore(window.start()) ? window.start() : hour).atOffset(AgriStore.CHINA),
                    byHour.get(hour)));
        }
        return result;
    }

    public PageResult<Map<String, Object>> report(Actor actor, Long plot, Window window, PageResult.Request page) {
        var params = reportArgs(actor, plot, window);
        var from = REPORT_FROM + scope(actor, "d.plot_id");
        long total = db.count("SELECT COUNT(*) FROM (SELECT d.id " + from + REPORT_GROUP + ") groups_count", params);
        params.put("limit", page.pageSize());
        params.put("offset", page.offset());
        var result = db.rows("SELECT " + REPORT_COLUMNS + from + REPORT_GROUP + REPORT_ORDER + " LIMIT :limit OFFSET :offset", params);
        return new PageResult<>(result, total, page.pageNum(), page.pageSize());
    }

    public byte[] export(Actor actor, Long plot, Window window) throws IOException {
        var params = reportArgs(actor, plot, window);
        params.put("limit", EXPORT_LIMIT + 1);
        var rows = db.rows("SELECT " + REPORT_COLUMNS + REPORT_FROM + scope(actor, "d.plot_id")
                + REPORT_GROUP + REPORT_ORDER + " LIMIT :limit", params);
        if (rows.size() > EXPORT_LIMIT) {
            throw ApiException.invalid("导出结果超过 10000 条，请缩小查询范围");
        }
        var keys = List.of("plotId", "deviceId", "metricCode", "unit", "count", "min", "max", "avg");
        var headings = List.of("地块编号", "设备编号", "指标", "单位", "有效样本", "最小值", "最大值", "平均值");
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("环境报表");
            var header = sheet.createRow(0);
            for (int col = 0; col < keys.size(); col++) {
                header.createCell(col).setCellValue(headings.get(col));
                sheet.setColumnWidth(col, 16 * 256);
            }
            for (int index = 0; index < rows.size(); index++) {
                var row = sheet.createRow(index + 1);
                for (int col = 0; col < keys.size(); col++) {
                    Object value = rows.get(index).get(keys.get(col));
                    if (value instanceof Number number && col >= 4) {
                        row.createCell(col).setCellValue(number.doubleValue());
                    } else if (value != null) {
                        row.createCell(col).setCellValue(value.toString());
                    }
                }
            }
            sheet.createFreezePane(0, 1);
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private static Map<String, Object> reportArgs(Actor actor, Long plot, Window window) {
        var params = filter(actor, FILTER_ONLY, plot);
        params.putAll(args("start", window.start(), "end", window.end()));
        return params;
    }
}
