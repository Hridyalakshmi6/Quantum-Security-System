package com.security.admin;

import com.security.auth.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final JdbcClient jdbc;
    private final AccountRecoveryService recovery;

    public AdminController(JdbcClient jdbc, AccountRecoveryService recovery) {
        this.jdbc = jdbc;
        this.recovery = recovery;
    }

    /** Needs ALERT_MANAGE (enforced in SecurityConfig). */
    @GetMapping("/alerts")
    public List<Map<String, Object>> alerts() {
        return jdbc.sql("""
                SELECT a.id, a.user_id, u.status AS user_status, u.username, a.level, a.risk_score, a.status, a.message,
                       CAST(a.created_at AS TEXT) AS created_at
                FROM alerts a JOIN users u ON u.id = a.user_id
                ORDER BY a.created_at DESC LIMIT 100""")
                .query((rs, n) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getString("id"));
                    m.put("userId", rs.getLong("user_id"));
                    m.put("userStatus", rs.getString("user_status"));
                    m.put("username", rs.getString("username"));
                    m.put("level", rs.getString("level"));
                    m.put("riskScore", rs.getBigDecimal("risk_score"));
                    m.put("status", rs.getString("status"));
                    m.put("message", rs.getString("message"));
                    m.put("createdAt", rs.getString("created_at"));
                    return m;
                }).list();
    }

    /** Needs ACCOUNT_RESTORE (enforced in SecurityConfig). */
    @PostMapping("/users/{id}/restore")
    public Map<String, Object> restore(@PathVariable long id, @AuthenticationPrincipal AuthUser admin,
                                       HttpServletRequest http) {
        return recovery.restore(admin, id, http.getRemoteAddr());
    }
}
