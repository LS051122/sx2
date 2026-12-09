package com.agri.controller;

import com.agri.common.ApiResponse;
import com.agri.common.PageResult;
import com.agri.security.AccessRule;
import com.agri.security.Actor;
import com.agri.service.ReportingService;
import com.agri.service.ReportingService.Summary;
import com.agri.service.ReportingService.TrendPoint;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

import static com.agri.security.RoleCode.*;
import static com.agri.service.IoTModels.*;

@RestController
@RequestMapping("/api")
public class ReportingController {
    private final ReportingService reports;

    public ReportingController(ReportingService reports) {
        this.reports = reports;
    }

    @GetMapping("/dashboard/summary")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "dashboard:read")
    public ApiResponse<Summary> summary(@RequestAttribute Actor actor,
            @RequestParam(required = false) Long plotId) {
        return ApiResponse.success(reports.summary(actor, plotId));
    }

    @GetMapping("/dashboard/trends")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "dashboard:read")
    public ApiResponse<List<TrendPoint>> trends(@RequestAttribute Actor actor,
            @RequestParam(required = false) Long plotId,
            @RequestParam MetricCode metricCode,
            @RequestParam OffsetDateTime startTime,
            @RequestParam OffsetDateTime endTime) {
        return ApiResponse.success(reports.trends(actor, plotId, metricCode, Window.of(startTime, endTime)));
    }

    @GetMapping("/reports/environment")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "report:read")
    public ApiResponse<PageResult<Map<String, Object>>> report(@RequestAttribute Actor actor,
            PageQuery page,
            @RequestParam(required = false) Long plotId,
            @RequestParam OffsetDateTime startTime,
            @RequestParam OffsetDateTime endTime) {
        return ApiResponse.success(reports.report(actor, plotId, Window.of(startTime, endTime), page.request()));
    }

    @GetMapping("/screen/summary")
    @AccessRule(roles = {ADMIN, OPS, REGULATOR}, permission = "screen:read")
    public ApiResponse<Summary> screen(@RequestAttribute Actor actor,
            @RequestParam(required = false) Long plotId) {
        return ApiResponse.success(reports.summary(actor, plotId));
    }

    @GetMapping("/reports/environment/export")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "report:read")
    public ResponseEntity<byte[]> export(@RequestAttribute Actor actor, @RequestParam(required = false) Long plotId,
            @RequestParam OffsetDateTime startTime, @RequestParam OffsetDateTime endTime) throws IOException {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=environment.xlsx")
                .body(reports.export(actor, plotId, Window.of(startTime, endTime)));
    }
}
