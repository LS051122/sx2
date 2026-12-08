package com.agri.controller;

import com.agri.common.ApiResponse;
import com.agri.common.PageResult;
import com.agri.security.AccessRule;
import com.agri.security.Actor;
import com.agri.service.AlertService;
import com.agri.service.AgricultureService.ReasonInput;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

import static com.agri.security.RoleCode.*;
import static com.agri.service.IoTModels.*;

@RestController
@RequestMapping("/api")
public class AlertController {
    private final AlertService service;

    public AlertController(AlertService service) {
        this.service = service;
    }

    @GetMapping("/alerts")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "alert:read")
    public ApiResponse<PageResult<Map<String, Object>>> alerts(@RequestAttribute Actor actor,
            PageQuery page,
            @RequestParam(required = false) Long plotId,
            @RequestParam(required = false) AlertStatus status,
            @RequestParam(required = false) AlertLevel level) {
        return ApiResponse.success(service.alerts(actor, page.request(), plotId, status, level));
    }

    @GetMapping("/alerts/{id}")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "alert:read")
    public ApiResponse<Map<String, Object>> alert(@RequestAttribute Actor actor,
            @PathVariable long id) {
        return ApiResponse.success(service.alert(actor, id));
    }

    @PostMapping("/alerts/{id}/acknowledge")
    @AccessRule(roles = {ADMIN, OPS}, permission = "alert:write")
    public ApiResponse<Void> acknowledge(@RequestAttribute Actor actor,
            @PathVariable long id) {
        service.transition(actor, id, AlertStatus.ACKNOWLEDGED, null);
        return ApiResponse.success(null);
    }

    @PostMapping("/alerts/{id}/resolve")
    @AccessRule(roles = {ADMIN, OPS}, permission = "alert:write")
    public ApiResponse<Void> resolve(@RequestAttribute Actor actor,
            @PathVariable long id,
            @Valid @RequestBody ReasonInput input) {
        service.transition(actor, id, AlertStatus.RESOLVED, input.reason());
        return ApiResponse.success(null);
    }

    @PostMapping("/alerts/{id}/archive")
    @AccessRule(roles = {ADMIN, OPS}, permission = "alert:write")
    public ApiResponse<Void> archive(@RequestAttribute Actor actor,
            @PathVariable long id) {
        service.transition(actor, id, AlertStatus.ARCHIVED, null);
        return ApiResponse.success(null);
    }

    @GetMapping("/alert-thresholds")
    @AccessRule(roles = {ADMIN, OPS}, permission = "alert:threshold")
    public ApiResponse<PageResult<Map<String, Object>>> thresholds(@RequestAttribute Actor actor,
            PageQuery page,
            @RequestParam(required = false) Long plotId) {
        return ApiResponse.success(service.thresholds(actor, page.request(), plotId));
    }

    @PostMapping("/alert-thresholds")
    @AccessRule(roles = {ADMIN, OPS}, permission = "alert:threshold")
    public ApiResponse<Long> createThreshold(@RequestAttribute Actor actor,
            @Valid @RequestBody ThresholdInput input) {
        return ApiResponse.success(service.saveThreshold(actor, null, input));
    }

    @PutMapping("/alert-thresholds/{id}")
    @AccessRule(roles = {ADMIN, OPS}, permission = "alert:threshold")
    public ApiResponse<Void> updateThreshold(@RequestAttribute Actor actor,
            @PathVariable long id,
            @Valid @RequestBody ThresholdInput input) {
        service.saveThreshold(actor, id, input);
        return ApiResponse.success(null);
    }
}
