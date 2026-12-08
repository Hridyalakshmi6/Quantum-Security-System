package com.security.admin;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AuditController {

    private final JdbcClient jdbc;

    public AuditController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Needs AUDIT_READ (enforced in SecurityConfig). Newest 200 entries; no IP addresses. */
    @GetMapping("/audit")
    public List<Map<String, Object>> audit() {
        return jdbc.sql("""
                SELECT a.id, CAST(a.created_at AS TEXT) AS created_at, u.username AS actor, a.action,
                       a.target_type, a.target_id, CAST(a.details AS TEXT) AS details
                FROM audit_logs a LEFT JOIN users u ON u.id = a.actor_user_id
                ORDER BY a.id DESC LIMIT 200""")
                .query((rs, n) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("createdAt", rs.getString("created_at"));
                    m.put("actor", rs.getString("actor"));
                    m.put("action", rs.getString("action"));
                    m.put("targetType", rs.getString("target_type"));
                    m.put("targetId", rs.getString("target_id"));
                    m.put("details", rs.getString("details"));
                    return m;
                }).list();
    }
}
