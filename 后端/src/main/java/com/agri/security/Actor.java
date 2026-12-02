package com.agri.security;

import com.agri.common.ApiException;
import java.util.List;

public record Actor(long id, String username, String realName, RoleCode role,
                    List<Long> plotIds, List<String> permissions) {
    public boolean admin() {
        return role == RoleCode.ADMIN;
    }

    public void requirePlot(long plotId) {
        if (!admin() && !plotIds.contains(plotId)) {
            throw ApiException.forbidden();
        }
    }
}
