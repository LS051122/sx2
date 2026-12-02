package com.agri.system;

import com.agri.common.BizException;
import com.agri.data.RoleMapper;
import com.agri.data.Tables.User;
import com.agri.data.UserMapper;
import com.agri.data.Values.RoleCode;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import static com.agri.data.Values.RoleCode.ADMIN;
import static com.agri.data.Values.RoleCode.FARMER;

@Component
@RequiredArgsConstructor
public class Access {
    private static final String ACTOR = Access.class.getName() + ".actor";
    private static final Set<String> DEMO_ACCOUNTS = Set.of("demo_admin", "demo_ops", "demo_farmer", "demo_other");
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "0:0:0:0:0:0:0:1", "::1", "::ffff:127.0.0.1");

    private final Environment environment;
    private final HttpServletRequest request;
    private final UserMapper users;
    private final RoleMapper roles;

    public Actor require(String permission, RoleCode... allowed) {
        var actor = current();
        if (!actor.permissions().contains(permission) || !Set.of(allowed).contains(actor.role())) {
            throw BizException.forbidden();
        }
        return actor;
    }

    public Actor current() {
        if (request.getAttribute(ACTOR) instanceof Actor actor) {
            return actor;
        }

        if (!environment.acceptsProfiles(Profiles.of("module3-demo")) || !isLocalRequest()) {
            throw new BizException(401, "请先登录");
        }
        var username = request.getHeader("X-Module3-Actor");
        username = username == null ? "demo_admin" : username;
        if (!DEMO_ACCOUNTS.contains(username)) {
            throw new BizException(401, "演示身份无效");
        }
        var user = users.selectOne(new QueryWrapper<User>().eq("username", username));
        if (user == null || !user.getEnabled()) {
            throw new BizException(401, "演示账号未启用");
        }
        var role = roles.selectById(user.getRoleId());
        if (role == null) {
            throw new BizException(401, "演示账号角色已变更");
        }
        var actor = new Actor(user.getId(), role.getCode(), Set.copyOf(users.plots(user.getId())),
                Set.copyOf(roles.permissions(role.getId())));
        request.setAttribute(ACTOR, actor);
        return actor;
    }

    private boolean isLocalRequest() {
        if (!LOOPBACK.contains(request.getRemoteAddr())) {
            return false;
        }
        // Vite appends the client's socket address even if a request supplies its own forwarded header.
        for (var forwarded : Collections.list(request.getHeaders("X-Forwarded-For"))) {
            for (var address : forwarded.split(",", -1)) {
                if (!LOOPBACK.contains(address.trim())) {
                    return false;
                }
            }
        }
        return true;
    }

    public record Actor(long id, RoleCode role, Set<Long> plotIds, Set<String> permissions) {
        public void checkPlot(Long plotId) {
            if (plotId != null && !isAdmin() && !plotIds.contains(plotId)) {
                throw BizException.forbidden();
            }
        }

        public <T> void scope(QueryWrapper<T> query, String plotColumn, Long plotId) {
            checkPlot(plotId);
            if (plotId != null) {
                query.eq(plotColumn, plotId);
            } else if (!isAdmin()) {
                if (plotIds.isEmpty()) {
                    query.apply("1 = 0");
                } else {
                    query.in(plotColumn, plotIds);
                }
            }
        }

        public boolean farmer() {
            return role == FARMER;
        }

        public boolean isAdmin() {
            return role == ADMIN;
        }

        public boolean hasPlotAccess() {
            return isAdmin() || !plotIds.isEmpty();
        }

        public Set<Long> plotScope() {
            return isAdmin() ? null : plotIds;
        }
    }
}
