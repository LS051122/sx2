package com.agri.controller;

import com.agri.common.ApiResponse;
import com.agri.common.PageResult;
import com.agri.security.AccessRule;
import com.agri.security.Actor;
import com.agri.service.AgricultureService;
import com.agri.service.AgricultureService.*;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

import static com.agri.security.RoleCode.*;

@RestController
@RequestMapping("/api")
public class AgricultureController {
    private final AgricultureService service;

    public AgricultureController(AgricultureService service) {
        this.service = service;
    }

    @GetMapping("/plots")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "plot:read")
    public ApiResponse<PageResult<Map<String, Object>>> plots(@RequestAttribute Actor actor, PageQuery page, @RequestParam(required = false) Long plotId) {
        return ApiResponse.success(service.plots(actor, page.request(), plotId));
    }

    @PostMapping("/plots")
    @AccessRule(roles = ADMIN, permission = "plot:write")
    public ApiResponse<Long> createPlot(@RequestAttribute Actor actor, @RequestBody @Valid PlotInput input) {
        return ApiResponse.success(service.createPlot(actor, input));
    }

    @GetMapping("/plots/{id}")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "plot:read")
    public ApiResponse<Map<String, Object>> plot(@RequestAttribute Actor actor, @PathVariable long id) {
        return ApiResponse.success(service.plot(actor, id));
    }

    @PutMapping("/plots/{id}")
    @AccessRule(roles = ADMIN, permission = "plot:write")
    public ApiResponse<Void> updatePlot(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid PlotInput input) {
        service.updatePlot(actor, id, input);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/plots/{id}")
    @AccessRule(roles = ADMIN, permission = "plot:write")
    public ApiResponse<Void> deletePlot(@RequestAttribute Actor actor, @PathVariable long id) {
        service.deletePlot(actor, id);
        return ApiResponse.success(null);
    }

    @GetMapping("/farm-tasks")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "task:read")
    public ApiResponse<PageResult<Map<String, Object>>> tasks(@RequestAttribute Actor actor, PageQuery page, @RequestParam(required = false) Long plotId,
            @RequestParam(required = false) TaskStatus status) {
        return ApiResponse.success(service.tasks(actor, page.request(), plotId, status));
    }

    @PostMapping("/farm-tasks")
    @AccessRule(roles = ADMIN, permission = "task:write")
    public ApiResponse<Long> createTask(@RequestAttribute Actor actor, @RequestBody @Valid TaskInput input) {
        return ApiResponse.success(service.createTask(actor, input));
    }

    @GetMapping("/farm-tasks/{id}")
    @AccessRule(roles = {ADMIN, OPS, FARMER, REGULATOR}, permission = "task:read")
    public ApiResponse<Map<String, Object>> task(@RequestAttribute Actor actor, @PathVariable long id) {
        return ApiResponse.success(service.task(actor, id));
    }

    @PutMapping("/farm-tasks/{id}")
    @AccessRule(roles = ADMIN, permission = "task:write")
    public ApiResponse<Void> updateTask(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid TaskInput input) {
        service.updateTask(actor, id, input);
        return ApiResponse.success(null);
    }

    @PostMapping("/farm-tasks/{id}/assign")
    @AccessRule(roles = ADMIN, permission = "task:write")
    public ApiResponse<Void> assign(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid AssignInput input) {
        service.assign(actor, id, input);
        return ApiResponse.success(null);
    }

    @PostMapping("/farm-tasks/{id}/start")
    @AccessRule(roles = FARMER, permission = "task:execute")
    public ApiResponse<Void> start(@RequestAttribute Actor actor, @PathVariable long id) {
        service.start(actor, id);
        return ApiResponse.success(null);
    }

    @PostMapping("/farm-tasks/{id}/complete")
    @AccessRule(roles = FARMER, permission = "task:execute")
    public ApiResponse<Void> complete(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid CompleteInput input) {
        service.complete(actor, id, input);
        return ApiResponse.success(null);
    }

    @PostMapping("/farm-tasks/{id}/cancel")
    @AccessRule(roles = ADMIN, permission = "task:write")
    public ApiResponse<Void> cancel(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid ReasonInput input) {
        service.cancel(actor, id, input);
        return ApiResponse.success(null);
    }
}
