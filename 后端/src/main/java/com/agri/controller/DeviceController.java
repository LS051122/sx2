package com.agri.controller;

import com.agri.common.ApiResponse;
import com.agri.common.PageResult;
import com.agri.security.AccessRule;
import com.agri.security.Actor;
import com.agri.service.DeviceService;
import com.agri.service.ControlService;
import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

import static com.agri.security.RoleCode.*;
import static com.agri.service.IoTModels.*;

@RestController
@RequestMapping("/api")
public class DeviceController {
    private final DeviceService devices;
    private final ControlService controls;

    public DeviceController(DeviceService devices, ControlService controls) {
        this.devices = devices;
        this.controls = controls;
    }

    @GetMapping("/devices")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "device:read")
    public ApiResponse<PageResult<Map<String, Object>>> devices(@RequestAttribute Actor actor,
            PageQuery page,
            @RequestParam(required = false) Long plotId,
            @RequestParam(required = false) DeviceType type,
            @RequestParam(required = false) OnlineStatus status) {
        return ApiResponse.success(devices.devices(actor, page.request(), plotId, type, status));
    }

    @PostMapping("/devices")
    @AccessRule(roles = {ADMIN, OPS}, permission = "device:write")
    public ApiResponse<Long> create(@RequestAttribute Actor actor,
            @Valid @RequestBody DeviceInput input) {
        return ApiResponse.success(devices.save(actor, null, input));
    }

    @GetMapping("/devices/{id}")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "device:read")
    public ApiResponse<Map<String, Object>> device(@RequestAttribute Actor actor,
            @PathVariable long id) {
        return ApiResponse.success(devices.device(actor, id));
    }

    @PutMapping("/devices/{id}")
    @AccessRule(roles = {ADMIN, OPS}, permission = "device:write")
    public ApiResponse<Void> update(@RequestAttribute Actor actor,
            @PathVariable long id,
            @Valid @RequestBody DeviceInput input) {
        devices.save(actor, id, input);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/devices/{id}")
    @AccessRule(roles = {ADMIN, OPS}, permission = "device:write")
    public ApiResponse<Void> delete(@RequestAttribute Actor actor,
            @PathVariable long id) {
        devices.delete(actor, id);
        return ApiResponse.success(null);
    }

    @GetMapping("/devices/{id}/metrics/latest")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "device:read")
    public ApiResponse<List<Map<String, Object>>> latest(@RequestAttribute Actor actor,
            @PathVariable long id) {
        return ApiResponse.success(devices.latest(actor, id));
    }

    @GetMapping("/devices/{id}/metrics/history")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "device:read")
    public ApiResponse<PageResult<Map<String, Object>>> history(@RequestAttribute Actor actor,
            @PathVariable long id,
            PageQuery page,
            @RequestParam MetricCode metricCode,
            @RequestParam OffsetDateTime startTime,
            @RequestParam OffsetDateTime endTime) {
        return ApiResponse.success(devices.history(actor, id, metricCode, Window.of(startTime, endTime), page.request()));
    }

    @PostMapping("/devices/{id}/control")
    @AccessRule(roles = {ADMIN, OPS, FARMER}, permission = "device:control")
    public ApiResponse<Map<String, Object>> control(@RequestAttribute Actor actor,
            @PathVariable long id,
            @Valid @RequestBody ControlInput input) {
        return ApiResponse.success(controls.control(actor, id, input));
    }

    @PutMapping("/devices/{id}/lock")
    @AccessRule(roles = {ADMIN, OPS}, permission = "device:lock")
    public ApiResponse<Void> lock(@RequestAttribute Actor actor,
            @PathVariable long id,
            @Valid @RequestBody LockInput input) {
        devices.lock(actor, id, input);
        return ApiResponse.success(null);
    }

    @PostMapping("/device-controls/batch")
    @AccessRule(roles = {ADMIN, OPS}, permission = "device:control")
    public ApiResponse<BatchResult> batch(@RequestAttribute Actor actor,
            @Valid @RequestBody BatchInput input) {
        return ApiResponse.success(controls.batch(actor, input));
    }

    @GetMapping("/control-commands")
    @AccessRule(roles = {ADMIN, OPS, FARMER}, permission = "device:control")
    public ApiResponse<PageResult<Map<String, Object>>> commands(@RequestAttribute Actor actor,
            PageQuery page,
            @RequestParam(required = false) Long deviceId) {
        return ApiResponse.success(controls.commands(actor, page.request(), deviceId));
    }

    @GetMapping("/control-commands/{id}")
    @AccessRule(roles = {ADMIN, OPS, FARMER}, permission = "device:control")
    public ApiResponse<Map<String, Object>> command(@RequestAttribute Actor actor,
            @PathVariable long id) {
        return ApiResponse.success(controls.command(actor, id));
    }
}
