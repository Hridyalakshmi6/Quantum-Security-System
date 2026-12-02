package com.security.config;

import com.security.auth.AuthUser;
import com.security.events.SecurityEventService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** An authenticated user lacked the permission: answer 403 and record a security event. */
@Component
public class SecurityAccessDeniedHandler implements AccessDeniedHandler {

    // Initial design values; Module 4 calibrates them.
    private static final int PERMISSION_DENIED_RISK = 25;
    private static final int ESCALATION_RISK = 40;

    private final SecurityEventService events;

    public SecurityAccessDeniedHandler(SecurityEventService events) {
        this.events = events;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException ex) throws IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthUser user) {
            String method = request.getMethod();
            String path = request.getRequestURI();            // no query string: it can carry secrets
            if (path.length() > 200) {
                path = path.substring(0, 200);
            }
            boolean escalation = "PUT".equals(method) && path.matches("/api/admin/users/[^/]+/role");
            events.record(user.userId(), user.sessionId(),
                    escalation ? "PRIVILEGE_ESCALATION_ATTEMPT" : "PERMISSION_DENIED", "RBAC",
                    escalation ? "HIGH" : "MEDIUM",
                    escalation ? ESCALATION_RISK : PERMISSION_DENIED_RISK,
                    (escalation ? "Role change refused: " : "Access denied to ") + method + " " + path,
                    method, path);
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"forbidden\"}");
    }
}
