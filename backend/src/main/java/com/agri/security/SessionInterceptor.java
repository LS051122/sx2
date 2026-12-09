package com.agri.security;

import com.agri.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class SessionInterceptor implements HandlerInterceptor {
    private final AuthService auth;

    public SessionInterceptor(AuthService auth) {
        this.auth = auth;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (CorsUtils.isPreFlightRequest(request) || !(handler instanceof HandlerMethod method)) {
            return true;
        }
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw ApiException.unauthorized();
        }
        AuthService.Session session = auth.authenticate(authorization.substring(7));
        Actor actor = session.actor();
        AccessRule rule = method.getMethodAnnotation(AccessRule.class);
        if (rule != null && (!Arrays.asList(rule.roles()).contains(actor.role())
                || !actor.permissions().contains(rule.permission()))) {
            throw ApiException.forbidden();
        }
        request.setAttribute("actor", actor);
        request.setAttribute("sessionId", session.id());
        return true;
    }
}
