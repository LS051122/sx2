package com.agri.controller;

import com.agri.common.ApiResponse;
import com.agri.common.PageResult;
import com.agri.security.AccessRule;
import com.agri.security.Actor;
import com.agri.service.IdentityService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

import static com.agri.security.RoleCode.ADMIN;

@RestController
@RequestMapping("/api")
public class IdentityController {
    private final IdentityService service;

    public IdentityController(IdentityService service) {
        this.service = service;
    }

    @GetMapping("/users")
    @AccessRule(roles = ADMIN, permission = "user:read")
    public ApiResponse<PageResult<Map<String, Object>>> users(PageQuery page) {
        return ApiResponse.success(service.users(page.request()));
    }

    @PostMapping("/users")
    @AccessRule(roles = ADMIN, permission = "user:write")
    public ApiResponse<Long> createUser(@RequestAttribute Actor actor, @RequestBody @Valid IdentityService.CreateUser input) {
        return ApiResponse.success(service.createUser(actor.id(), input));
    }

    @GetMapping("/users/{id}")
    @AccessRule(roles = ADMIN, permission = "user:read")
    public ApiResponse<Map<String, Object>> user(@PathVariable long id) {
        return ApiResponse.success(service.user(id));
    }

    @PutMapping("/users/{id}")
    @AccessRule(roles = ADMIN, permission = "user:write")
    public ApiResponse<Void> updateUser(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid IdentityService.UserInput input) {
        service.updateUser(actor.id(), id, input);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/users/{id}")
    @AccessRule(roles = ADMIN, permission = "user:write")
    public ApiResponse<Void> deleteUser(@RequestAttribute Actor actor, @PathVariable long id) {
        service.deleteUser(actor.id(), id);
        return ApiResponse.success(null);
    }

    @GetMapping("/roles")
    @AccessRule(roles = ADMIN, permission = "role:read")
    public ApiResponse<PageResult<Map<String, Object>>> roles(PageQuery page) {
        return ApiResponse.success(service.roles(page.request()));
    }

    @PostMapping("/roles")
    @AccessRule(roles = ADMIN, permission = "role:write")
    public ApiResponse<Long> createRole(@RequestAttribute Actor actor, @RequestBody @Valid IdentityService.RoleInput input) {
        return ApiResponse.success(service.createRole(actor.id(), input));
    }

    @GetMapping("/roles/{id}")
    @AccessRule(roles = ADMIN, permission = "role:read")
    public ApiResponse<Map<String, Object>> role(@PathVariable long id) {
        return ApiResponse.success(service.role(id));
    }

    @PutMapping("/roles/{id}")
    @AccessRule(roles = ADMIN, permission = "role:write")
    public ApiResponse<Void> updateRole(@RequestAttribute Actor actor, @PathVariable long id, @RequestBody @Valid IdentityService.RoleInput input) {
        service.updateRole(actor.id(), id, input);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/roles/{id}")
    @AccessRule(roles = ADMIN, permission = "role:write")
    public ApiResponse<Void> deleteRole(@RequestAttribute Actor actor, @PathVariable long id) {
        service.deleteRole(actor.id(), id);
        return ApiResponse.success(null);
    }

    @GetMapping("/permissions")
    @AccessRule(roles = ADMIN, permission = "role:read")
    public ApiResponse<List<Map<String, Object>>> permissions() {
        return ApiResponse.success(service.permissions());
    }

    @GetMapping("/audit-logs")
    @AccessRule(roles = ADMIN, permission = "audit:read")
    public ApiResponse<PageResult<Map<String, Object>>> audits(PageQuery page, @RequestParam(required = false) Long operatorId) {
        return ApiResponse.success(service.audits(page.request(), operatorId));
    }
}
