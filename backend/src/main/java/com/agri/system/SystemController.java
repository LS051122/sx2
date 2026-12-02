package com.agri.system;

import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.Result;
import com.agri.common.SafeId;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import static com.agri.system.SystemDtos.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SystemController {
    private final SystemService system;
    private final AuditService audit;

    @GetMapping("/users")
    Result<PageResult<UserView>> users(@Valid @ModelAttribute Paging paging) {
        return Result.ok(system.users(paging));
    }

    @PostMapping("/users")
    Result<Long> createUser(@Valid @RequestBody CreateUser input) {
        return Result.ok(system.createUser(input));
    }

    @GetMapping("/users/{id}")
    Result<UserView> user(@PathVariable @SafeId long id) {
        return Result.ok(system.user(id));
    }

    @PutMapping("/users/{id}")
    Result<Void> updateUser(@PathVariable @SafeId long id, @Valid @RequestBody UpdateUser input) {
        system.updateUser(id, input);
        return Result.ok();
    }

    @DeleteMapping("/users/{id}")
    Result<Void> deleteUser(@PathVariable @SafeId long id) {
        system.deleteUser(id);
        return Result.ok();
    }

    @GetMapping("/roles")
    Result<PageResult<RoleView>> roles(@Valid @ModelAttribute Paging paging) {
        return Result.ok(system.roles(paging));
    }

    @PostMapping("/roles")
    Result<Long> createRole(@Valid @RequestBody RoleInput input) {
        return Result.ok(system.createRole(input));
    }

    @GetMapping("/roles/{id}")
    Result<RoleView> role(@PathVariable @SafeId long id) {
        return Result.ok(system.role(id));
    }

    @PutMapping("/roles/{id}")
    Result<Void> updateRole(@PathVariable @SafeId long id, @Valid @RequestBody RoleInput input) {
        system.updateRole(id, input);
        return Result.ok();
    }

    @DeleteMapping("/roles/{id}")
    Result<Void> deleteRole(@PathVariable @SafeId long id) {
        system.deleteRole(id);
        return Result.ok();
    }

    @GetMapping("/permissions")
    Result<List<PermissionView>> permissions() {
        return Result.ok(system.permissions());
    }

    @GetMapping("/audit-logs")
    Result<PageResult<AuditService.View>> audits(@Valid @ModelAttribute Paging paging,
                                                @RequestParam(required = false) @SafeId Long operatorId) {
        return Result.ok(audit.page(paging, operatorId));
    }
}
