package com.agri.service;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import com.agri.mapper.AgriStore;
import com.agri.security.AuthService;
import com.agri.security.RoleCode;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.mapper.AgriStore.args;

@Service
public class IdentityService {
    private static final String USER_FIELDS = "id,username,real_name,role_id,enabled,created_at";
    private static final String USER = "SELECT " + USER_FIELDS + " FROM agri_user WHERE id=:id";
    private static final String ROLE = "SELECT id,name,code FROM agri_role WHERE id=:id";
    private static final long MAX_ID = 9007199254740991L;
    private final AgriStore db;
    private final AuthService auth;

    public IdentityService(AgriStore db, AuthService auth) {
        this.db = db;
        this.auth = auth;
    }

    public record CreateUser(@NotNull @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{3,31}$") String username,
                             @NotBlank @Size(max = 50) String realName, @NotNull @Positive @Max(MAX_ID) Long roleId,
                             @NotNull List<@NotNull @Positive @Max(MAX_ID) Long> plotIds, @NotNull Boolean enabled,
                             @NotBlank @Size(min = 8, max = 64) String initialPassword) {
        UserInput details() {
            return new UserInput(username, realName, roleId, plotIds, enabled);
        }
    }

    public record UserInput(@NotNull @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{3,31}$") String username,
                            @NotBlank @Size(max = 50) String realName, @NotNull @Positive @Max(MAX_ID) Long roleId,
                            @NotNull List<@NotNull @Positive @Max(MAX_ID) Long> plotIds, @NotNull Boolean enabled) {}

    public record RoleInput(@NotBlank @Size(max = 30) String name, @NotNull RoleCode code,
                            @NotNull List<@NotBlank @Size(max = 80) String> permissionCodes) {}

    @Transactional
    public void bootstrap(String username, String password) {
        db.lockWrites();
        if (db.count("SELECT COUNT(*) FROM agri_user", Map.of()) == 0) {
            if (!username.matches("^[A-Za-z][A-Za-z0-9_]{3,31}$")
                    || password.isBlank() || password.length() < 8 || password.length() > 64) {
                throw new IllegalArgumentException("Invalid bootstrap administrator account configuration");
            }
            insertUser(new UserInput(username, "系统管理员", 1L, List.of(), true), password);
        }
    }

    public PageResult<Map<String, Object>> users(PageResult.Request page) {
        var result = db.page(USER_FIELDS, """
                FROM agri_user WHERE LOWER(username) LIKE :pattern ESCAPE '!' OR LOWER(real_name) LIKE :pattern ESCAPE '!'
                """, "id DESC", args("pattern", page.pattern().toLowerCase(Locale.ROOT)), page);
        result.records().forEach(this::includePlots);
        return result;
    }

    public Map<String, Object> user(long id) {
        return includePlots(db.require(USER, args("id", id), "用户不存在"));
    }

    @Transactional
    public long createUser(long actor, CreateUser input) {
        db.lockWrites();
        long id = insertUser(input.details(), input.initialPassword());
        db.audit(actor, "user:create", "user", id);
        return id;
    }

    private long insertUser(UserInput input, String password) {
        db.require(ROLE, args("id", input.roleId()), "角色不存在");
        Map<String, Object> params = userArgs(input);
        params.put("hash", auth.hash(password));
        params.put("now", AgriStore.now());
        long id = db.insert("""
                INSERT INTO agri_user(username,real_name,role_id,enabled,password_hash,created_at)
                VALUES(:name,:real,:role,:enabled,:hash,:now)
                """, params);
        replacePlotGrants(id, input.plotIds());
        return id;
    }

    @Transactional
    public void updateUser(long actor, long id, UserInput input) {
        db.lockWrites();
        Map<String, Object> previous = db.require(USER + " FOR UPDATE", args("id", id), "用户不存在");
        Map<String, Object> newRole = db.require(ROLE, args("id", input.roleId()), "角色不存在");
        if (!input.enabled() || !"ADMIN".equals(newRole.get("code"))) {
            requireOtherAdmin(id);
        }
        if (!"FARMER".equals(newRole.get("code")) && db.count("""
                SELECT COUNT(*) FROM agri_plot WHERE farmer_id=:id
                """, args("id", id)) > 0) {
            throw ApiException.conflict("用户仍是地块负责人");
        }
        var params = userArgs(input);
        params.put("id", id);
        db.write("UPDATE agri_user SET username=:name,real_name=:real,role_id=:role,enabled=:enabled WHERE id=:id", params);
        replacePlotGrants(id, input.plotIds());
        if (!input.enabled() || ((Number) previous.get("roleId")).longValue() != input.roleId()) {
            auth.revoke(id);
        }
        db.audit(actor, "user:update", "user", id);
    }

    @Transactional
    public void deleteUser(long actor, long id) {
        db.lockWrites();
        db.require(USER + " FOR UPDATE", args("id", id), "用户不存在");
        if (actor == id) {
            throw ApiException.conflict("不能删除当前登录账号");
        }
        requireOtherAdmin(id);
        db.write("DELETE FROM agri_user WHERE id=:id", args("id", id));
        db.audit(actor, "user:delete", "user", id);
    }

    public PageResult<Map<String, Object>> roles(PageResult.Request page) {
        var result = db.page("id,name,code", "FROM agri_role WHERE LOWER(name) LIKE :pattern ESCAPE '!' OR LOWER(code) LIKE :pattern ESCAPE '!'",
                "id", args("pattern", page.pattern().toLowerCase(Locale.ROOT)), page);
        result.records().forEach(this::includePermissions);
        return result;
    }

    public Map<String, Object> role(long id) {
        return includePermissions(db.require(ROLE, args("id", id), "角色不存在"));
    }

    @Transactional
    public long createRole(long actor, RoleInput input) {
        db.lockWrites();
        long id = db.insert("INSERT INTO agri_role(name,code) VALUES(:name,:code)",
                args("name", input.name().strip(), "code", input.code().name()));
        replacePermissions(id, input.permissionCodes());
        db.audit(actor, "role:create", "role", id);
        return id;
    }

    @Transactional
    public void updateRole(long actor, long id, RoleInput input) {
        db.lockWrites();
        var old = db.require(ROLE, args("id", id), "角色不存在");
        if (!old.get("code").equals(input.code().name())) {
            if (id <= 4 || db.count("SELECT COUNT(*) FROM agri_user WHERE role_id=:id", args("id", id)) > 0) {
                throw ApiException.conflict("内置或在用角色的类别不可修改");
            }
        }
        if (id == 1 && !input.permissionCodes().containsAll(List.of("user:read", "user:write", "role:read", "role:write"))) {
            throw ApiException.conflict("内置管理员必须保留账号和角色管理权限");
        }
        db.write("UPDATE agri_role SET name=:name,code=:code WHERE id=:id",
                args("name", input.name().strip(), "code", input.code().name(), "id", id));
        replacePermissions(id, input.permissionCodes());
        db.audit(actor, "role:update", "role", id);
    }

    @Transactional
    public void deleteRole(long actor, long id) {
        db.lockWrites();
        db.require(ROLE, args("id", id), "角色不存在");
        if (id <= 4) {
            throw ApiException.conflict("内置角色不可删除");
        }
        db.write("DELETE FROM agri_role_permission WHERE role_id=:id", args("id", id));
        db.write("DELETE FROM agri_role WHERE id=:id", args("id", id));
        db.audit(actor, "role:delete", "role", id);
    }

    public List<Map<String, Object>> permissions() {
        return db.rows("SELECT code,name,type,parent_code FROM agri_permission ORDER BY code", Map.of());
    }

    public PageResult<Map<String, Object>> audits(PageResult.Request page, Long operatorId) {
        return db.page("id,operator_id,operation,target_type,target_id,result,created_at", """
                FROM agri_audit WHERE (:operator IS NULL OR operator_id=:operator)
                AND (LOWER(operation) LIKE :pattern ESCAPE '!' OR LOWER(target_type) LIKE :pattern ESCAPE '!')
                """, "id DESC", args("operator", operatorId, "pattern", page.pattern().toLowerCase(Locale.ROOT)), page);
    }

    private Map<String, Object> includePlots(Map<String, Object> user) {
        user.put("plotIds", auth.plotIds(((Number) user.get("id")).longValue()));
        return user;
    }

    private Map<String, Object> includePermissions(Map<String, Object> role) {
        role.put("permissionCodes", auth.permissionCodes((Number) role.get("id")));
        return role;
    }

    private static Map<String, Object> userArgs(UserInput input) {
        return args("name", input.username().toLowerCase(Locale.ROOT), "real", input.realName().strip(),
                "role", input.roleId(), "enabled", input.enabled());
    }

    private void replacePlotGrants(long id, List<Long> plotIds) {
        db.write("DELETE FROM agri_user_plot WHERE user_id=:id", args("id", id));
        for (long plot : plotIds.stream().distinct().toList()) {
            db.write("INSERT INTO agri_user_plot(user_id,plot_id) VALUES(:id,:plot)", args("id", id, "plot", plot));
        }
    }

    private void replacePermissions(long id, List<String> codes) {
        db.write("DELETE FROM agri_role_permission WHERE role_id=:id", args("id", id));
        for (String code : codes.stream().distinct().toList()) {
            db.write("""
                    INSERT INTO agri_role_permission(role_id,permission_code) VALUES(:id,:code)
                    """, args("id", id, "code", code));
        }
    }

    private void requireOtherAdmin(long removedId) {
        if (db.count("SELECT COUNT(*) FROM agri_user WHERE enabled=TRUE AND role_id=1 AND id<>:id",
                args("id", removedId)) == 0) {
            throw ApiException.conflict("必须至少保留一个启用的内置管理员");
        }
    }
}
