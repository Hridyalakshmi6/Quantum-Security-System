package com.security.admin;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class DashboardController {

    // {SQL column, JSON key}. Needs DASHBOARD_VIEW (enforced in SecurityConfig).
    private static final String[][] COLUMNS = {
            {"total_users", "totalUsers"},
            {"restricted_users", "restrictedUsers"},
            {"active_sessions", "activeSessions"},
            {"restricted_sessions", "restrictedSessions"},
            {"open_alerts", "openAlerts"},
            {"successful_logins_24h", "successfulLogins24h"},
            {"failed_logins_24h", "failedLogins24h"},
            {"unauthorized_24h", "unauthorizedAttempts24h"},
            {"impostor_24h", "impostorDetections24h"},
            {"host_24h", "hostAlerts24h"},
            {"network_24h", "networkAlerts24h"},
            {"events_24h", "securityEvents24h"},
    };

    private static final String SQL = """
            SELECT
              (SELECT count(*) FROM users) AS total_users,
              (SELECT count(*) FROM users WHERE status = 'RESTRICTED') AS restricted_users,
              (SELECT count(*) FROM sessions WHERE status = 'ACTIVE' AND expires_at > now()) AS active_sessions,
              (SELECT count(*) FROM sessions WHERE status = 'RESTRICTED') AS restricted_sessions,
              (SELECT count(*) FROM alerts WHERE status <> 'RESOLVED') AS open_alerts,
              (SELECT count(*) FROM audit_logs WHERE action = 'LOGIN_SUCCESS'
                 AND created_at > now() - interval '24 hours') AS successful_logins_24h,
              (SELECT count(*) FROM audit_logs WHERE action = 'LOGIN_FAILED'
                 AND created_at > now() - interval '24 hours') AS failed_logins_24h,
              (SELECT count(*) FROM security_events
                 WHERE event_type IN ('PERMISSION_DENIED', 'PRIVILEGE_ESCALATION_ATTEMPT')
                 AND created_at > now() - interval '24 hours') AS unauthorized_24h,
              (SELECT count(*) FROM security_events WHERE source_module = 'AUTH_ML'
                 AND created_at > now() - interval '24 hours') AS impostor_24h,
              (SELECT count(*) FROM security_events WHERE source_module = 'HOST_IDS'
                 AND created_at > now() - interval '24 hours') AS host_24h,
              (SELECT count(*) FROM security_events WHERE source_module = 'NETWORK_IDS'
                 AND created_at > now() - interval '24 hours') AS network_24h,
              (SELECT count(*) FROM security_events
                 WHERE created_at > now() - interval '24 hours') AS events_24h""";

    private final JdbcClient jdbc;

    public DashboardController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        return jdbc.sql(SQL).query((rs, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            for (String[] c : COLUMNS) {
                m.put(c[1], rs.getLong(c[0]));
            }
            m.put("windowHours", 24);
            return m;
        }).single();
    }
}
