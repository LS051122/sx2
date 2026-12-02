package com.agri.system;

import com.agri.common.BizException;
import com.agri.common.EntityLookup;
import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.Times;
import com.agri.data.PermissionMapper;
import com.agri.data.PlotMapper;
import com.agri.data.RoleMapper;
import com.agri.data.UserMapper;
import com.agri.data.Tables.Permission;
import com.agri.data.Tables.Plot;
import com.agri.data.Tables.Role;
import com.agri.data.Tables.User;
import com.agri.data.Values.RoleCode;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.data.Values.RoleCode.ADMIN;
import static com.agri.data.Values.RoleCode.FARMER;
import static com.agri.data.Values.RoleCode.OPS;
import static com.agri.system.SystemDtos.*;

@Service
@RequiredArgsConstructor
public class SystemService {
    private static final Set<String> ADMIN_MANAGEMENT = Set.of("user:manage", "role:manage");
    private static final Set<RoleCode> BUILT_IN_ROLES = Set.of(ADMIN, OPS, FARMER);

    private final UserMapper users;
    private final RoleMapper roles;
    private final PermissionMapper permissions;
    private final PlotMapper plots;
    private final Access access;
    private final AuditService audit;
    private final Clock clock;
    private final Pbkdf2PasswordEncoder passwordEncoder = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();

    public PageResult<UserView> users(Paging paging) {
        access.require("user:manage", ADMIN);
        var query = new QueryWrapper<User>()
                .and(paging.hasKeyword(), q -> q.like("username", paging.keyword()).or().like("real_name", paging.keyword()))
                .orderByAsc("id");
        return PageResult.map(users.selectPage(paging.page(), query), this::userView);
    }

    public UserView user(long id) {
        access.require("user:manage", ADMIN);
        return userView(findUser(id));
    }

    @Transactional
    public long createUser(CreateUser input) {
        var actor = access.require("user:manage", ADMIN);
        roles.lockCatalog();
        var user = new User();
        findRole(input.roleId());
        applyUserFields(user, input);
        user.setPasswordHash(passwordEncoder.encode(input.initialPassword()));
        user.setCreatedAt(Times.now(clock));
        users.insert(user);
        replacePlots(user.getId(), input.plotIds());
        audit.record(actor.id(), "user:create", "USER", user.getId());
        return user.getId();
    }

    @Transactional
    public void updateUser(long id, UpdateUser input) {
        var actor = access.require("user:manage", ADMIN);
        roles.lockCatalog();
        var user = findUser(id);
        audit.recordOnRollback(actor.id(), "user:update", "USER", id);
        var newRole = findRole(input.roleId());
        if (!input.enabled() || newRole.getCode() != ADMIN) {
            protectLastAdmin(user);
        }
        if (newRole.getCode() != FARMER &&
                plots.exists(new QueryWrapper<Plot>().eq("farmer_id", id))) {
            throw BizException.conflict("请先转移该用户名下的地块");
        }
        applyUserFields(user, input);
        users.updateById(user);
        replacePlots(id, input.plotIds());
        audit.record(actor.id(), "user:update", "USER", id);
    }

    @Transactional
    public void deleteUser(long id) {
        var actor = access.require("user:manage", ADMIN);
        roles.lockCatalog();
        var user = findUser(id);
        audit.recordOnRollback(actor.id(), "user:delete", "USER", id);
        protectLastAdmin(user);
        users.deleteById(id);
        audit.record(actor.id(), "user:delete", "USER", id);
    }

    public PageResult<RoleView> roles(Paging paging) {
        access.require("role:manage", ADMIN);
        var query = new QueryWrapper<Role>()
                .and(paging.hasKeyword(), q -> q.like("name", paging.keyword()).or().like("code", paging.keyword()))
                .orderByAsc("id");
        return PageResult.map(roles.selectPage(paging.page(), query), this::roleView);
    }

    public RoleView role(long id) {
        access.require("role:manage", ADMIN);
        return roleView(findRole(id));
    }

    @Transactional
    public long createRole(RoleInput input) {
        var actor = access.require("role:manage", ADMIN);
        roles.lockCatalog();
        var role = new Role();
        applyRoleFields(role, input);
        roles.insert(role);
        replacePermissions(role.getId(), input.permissionCodes());
        audit.record(actor.id(), "role:create", "ROLE", role.getId());
        return role.getId();
    }

    @Transactional
    public void updateRole(long id, RoleInput input) {
        var actor = access.require("role:manage", ADMIN);
        roles.lockCatalog();
        var role = findRole(id);
        audit.recordOnRollback(actor.id(), "role:update", "ROLE", id);
        if (role.getCode() != input.code() &&
                (BUILT_IN_ROLES.contains(role.getCode()) || users.exists(new QueryWrapper<User>().eq("role_id", id)))) {
            throw BizException.conflict("内置角色或已分配给用户的角色不能变更编码");
        }
        applyRoleFields(role, input);
        roles.updateById(role);
        replacePermissions(id, input.permissionCodes());
        audit.record(actor.id(), "role:update", "ROLE", id);
    }

    @Transactional
    public void deleteRole(long id) {
        var actor = access.require("role:manage", ADMIN);
        roles.lockCatalog();
        var role = findRole(id);
        audit.recordOnRollback(actor.id(), "role:delete", "ROLE", id);
        if (BUILT_IN_ROLES.contains(role.getCode())) {
            throw BizException.conflict("内置角色不能删除");
        }
        roles.deleteById(id);
        audit.record(actor.id(), "role:delete", "ROLE", id);
    }

    public List<PermissionView> permissions() {
        access.require("role:manage", ADMIN);
        return permissions.selectList(new QueryWrapper<Permission>().orderByDesc("type").orderByAsc("code"))
                .stream().map(permission -> new PermissionView(permission.getCode(), permission.getName(),
                        permission.getType(), permission.getParentCode())).toList();
    }

    private void applyUserFields(User user, UserFields input) {
        user.setUsername(input.username());
        user.setRealName(input.realName());
        user.setRoleId(input.roleId());
        user.setEnabled(input.enabled());
    }

    private void applyRoleFields(Role role, RoleInput input) {
        if (input.code() == ADMIN && !input.permissionCodes().containsAll(ADMIN_MANAGEMENT)) {
            throw BizException.badRequest("管理员角色必须保留用户和角色管理权限");
        }
        role.setName(input.name());
        role.setCode(input.code());
    }

    private void replacePlots(long id, List<Long> incoming) {
        var plotIds = new LinkedHashSet<>(incoming);
        if (!plotIds.isEmpty() && plots.selectByIds(plotIds).size() != plotIds.size()) {
            throw BizException.badRequest("授权地块不存在");
        }
        users.deletePlots(id);
        plotIds.forEach(plotId -> users.grantPlot(id, plotId));
    }

    private void replacePermissions(long id, List<String> incoming) {
        var codes = new LinkedHashSet<>(incoming);
        if (!codes.isEmpty() && permissions.selectByIds(codes).size() != codes.size()) {
            throw BizException.badRequest("权限码不存在");
        }
        roles.deletePermissions(id);
        codes.forEach(code -> roles.grant(id, code));
    }

    private void protectLastAdmin(User user) {
        if (user.getEnabled() && findRole(user.getRoleId()).getCode() == ADMIN && users.countEnabledAdmins() <= 1) {
            throw BizException.conflict("最后一个启用的管理员不能删除、停用或降级");
        }
    }

    private User findUser(long id) {
        return EntityLookup.require(users, id, "用户", false);
    }

    private Role findRole(long id) {
        return EntityLookup.require(roles, id, "角色", false);
    }

    private UserView userView(User user) {
        return new UserView(user.getId(), user.getUsername(), user.getRealName(), user.getRoleId(),
                users.plots(user.getId()), user.getEnabled(), Times.api(user.getCreatedAt()));
    }

    private RoleView roleView(Role role) {
        return new RoleView(role.getId(), role.getName(), role.getCode(), roles.permissions(role.getId()));
    }

}
