package com.agri.controller;

import com.agri.common.ApiResponse;
import com.agri.common.PageResult;
import com.agri.security.AccessRule;
import com.agri.security.Actor;
import com.agri.service.AgricultureService.ReasonInput;
import com.agri.service.MaterialService;
import com.agri.service.MaterialService.MaterialInput;
import com.agri.service.MaterialService.MovementInput;
import com.agri.service.TraceService;
import com.agri.service.TraceService.HarvestInput;
import com.agri.service.TraceService.TraceInput;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

import static com.agri.security.RoleCode.*;

@RestController
@RequestMapping("/api")
public class FarmProductionController {
    private final MaterialService materials;
    private final TraceService traces;

    public FarmProductionController(MaterialService materials, TraceService traces) {
        this.materials = materials;
        this.traces = traces;
    }

    @GetMapping("/materials")
    @AccessRule(roles = {ADMIN, FARMER}, permission = "material:read")
    public ApiResponse<PageResult<Map<String, Object>>> materials(@RequestAttribute Actor actor, PageQuery page, @RequestParam(required = false) Long plotId) {
        return ApiResponse.success(materials.materials(actor, page.request(), plotId));
    }

    @PostMapping("/materials")
    @AccessRule(roles = ADMIN, permission = "material:write")
    public ApiResponse<Long> createMaterial(@RequestAttribute Actor actor, @RequestBody @Valid MaterialInput input) {
        return ApiResponse.success(materials.create(actor, input));
    }

    @GetMapping("/materials/{id}")
    @AccessRule(roles = {ADMIN, FARMER}, permission = "material:read")
    public ApiResponse<Map<String, Object>> material(@PathVariable long id) {
        return ApiResponse.success(materials.material(id));
    }

    @PutMapping("/materials/{id}")
    @AccessRule(roles = ADMIN, permission = "material:write")
    public ApiResponse<Void> updateMaterial(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid MaterialInput input) {
        materials.update(actor, id, input);
        return ApiResponse.success(null);
    }

    @GetMapping("/material-movements")
    @AccessRule(roles = {ADMIN, FARMER}, permission = "material:read")
    public ApiResponse<PageResult<Map<String, Object>>> movements(@RequestAttribute Actor actor, PageQuery page, @RequestParam(required = false) Long plotId) {
        return ApiResponse.success(materials.movements(actor, page.request(), plotId));
    }

    @PostMapping("/material-movements")
    @AccessRule(roles = {ADMIN, FARMER}, permission = "material:move")
    public ApiResponse<Long> move(@RequestAttribute Actor actor, @RequestBody @Valid MovementInput input) {
        return ApiResponse.success(materials.move(actor, input));
    }

    @GetMapping("/harvests")
    @AccessRule(roles = {ADMIN, FARMER, REGULATOR}, permission = "harvest:read")
    public ApiResponse<PageResult<Map<String, Object>>> harvests(@RequestAttribute Actor actor, PageQuery page, @RequestParam(required = false) Long plotId) {
        return ApiResponse.success(traces.harvests(actor, page.request(), plotId));
    }

    @PostMapping("/harvests")
    @AccessRule(roles = {ADMIN, FARMER}, permission = "harvest:write")
    public ApiResponse<Long> createHarvest(@RequestAttribute Actor actor, @RequestBody @Valid HarvestInput input) {
        return ApiResponse.success(traces.createHarvest(actor, input));
    }

    @GetMapping("/harvests/{id}")
    @AccessRule(roles = {ADMIN, FARMER, REGULATOR}, permission = "harvest:read")
    public ApiResponse<Map<String, Object>> harvest(@RequestAttribute Actor actor, @PathVariable long id) {
        return ApiResponse.success(traces.harvest(actor, id));
    }

    @PutMapping("/harvests/{id}")
    @AccessRule(roles = {ADMIN, FARMER}, permission = "harvest:write")
    public ApiResponse<Void> updateHarvest(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid HarvestInput input) {
        traces.updateHarvest(actor, id, input);
        return ApiResponse.success(null);
    }

    @GetMapping("/traces")
    @AccessRule(roles = {ADMIN, FARMER, REGULATOR}, permission = "trace:read")
    public ApiResponse<PageResult<Map<String, Object>>> traces(@RequestAttribute Actor actor, PageQuery page, @RequestParam(required = false) Long plotId) {
        return ApiResponse.success(traces.traces(actor, page.request(), plotId));
    }

    @PostMapping("/traces")
    @AccessRule(roles = {ADMIN, FARMER}, permission = "trace:write")
    public ApiResponse<Long> createTrace(@RequestAttribute Actor actor, @RequestBody @Valid TraceInput input) {
        return ApiResponse.success(traces.createTrace(actor, input));
    }

    @GetMapping("/traces/{id}")
    @AccessRule(roles = {ADMIN, FARMER, REGULATOR}, permission = "trace:read")
    public ApiResponse<Map<String, Object>> trace(@RequestAttribute Actor actor, @PathVariable long id) {
        return ApiResponse.success(traces.trace(actor, id));
    }

    @PutMapping("/traces/{id}")
    @AccessRule(roles = {ADMIN, FARMER}, permission = "trace:write")
    public ApiResponse<Void> updateTrace(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid TraceInput input) {
        traces.updateTrace(actor, id, input);
        return ApiResponse.success(null);
    }

    @PostMapping("/traces/{id}/publish")
    @AccessRule(roles = ADMIN, permission = "trace:publish")
    public ApiResponse<Void> publish(@RequestAttribute Actor actor, @PathVariable long id) {
        traces.publish(actor, id);
        return ApiResponse.success(null);
    }

    @PostMapping("/traces/{id}/revoke")
    @AccessRule(roles = ADMIN, permission = "trace:publish")
    public ApiResponse<Void> revoke(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid ReasonInput input) {
        traces.revoke(actor, id, input);
        return ApiResponse.success(null);
    }

    @GetMapping("/public/traces/{traceCode}")
    public ApiResponse<Map<String, Object>> publicTrace(@PathVariable String traceCode) {
        return ApiResponse.success(traces.published(traceCode));
    }
}
