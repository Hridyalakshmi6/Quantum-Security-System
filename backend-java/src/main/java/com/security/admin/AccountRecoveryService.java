package com.security.admin;

import com.security.auth.AuthUser;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AccountRecoveryService {

    private final JdbcClient jdbc;

    public AccountRecoveryService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Caller must hold ACCOUNT_RESTORE (enforced in SecurityConfig). */
    @Transactional
    public Map<String, Object> restore(AuthUser admin, long targetId, String ip) {
        if (admin.userId() == targetId) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "you cannot restore your own account");
        }
        String status = jdbc.sql("SELECT status FROM users WHERE id = :id")
                .param("id", targetId).query(String.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "user not found"));
        if (!"RESTRICTED".equals(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "account is not restricted");
        }

        jdbc.sql("UPDATE users SET status = 'ACTIVE', failed_login_count = 0, locked_until = NULL WHERE id = :id")
                .param("id", targetId).update();
        // Old sessions are revoked: the user must log in again.
        jdbc.sql("UPDATE sessions SET status = 'REVOKED', revoked_at = now() "
                + "WHERE user_id = :id AND status IN ('ACTIVE', 'RESTRICTED')")
                .param("id", targetId).update();
        // Old evidence is resolved so it cannot instantly re-trigger a restriction.
        jdbc.sql("UPDATE security_events SET status = 'RESOLVED' WHERE user_id = :id AND status <> 'RESOLVED'")
                .param("id", targetId).update();
        jdbc.sql("UPDATE alerts SET status = 'RESOLVED' WHERE user_id = :id AND status <> 'RESOLVED'")
                .param("id", targetId).update();
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details, ip_address)
                VALUES (:actor, 'ACCOUNT_RESTORED', 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('approved_by', CAST(:actor AS BIGINT)), CAST(:ip AS INET))""")
                .param("actor", admin.userId()).param("tid", String.valueOf(targetId)).param("ip", ip)
                .update();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", targetId);
        out.put("status", "ACTIVE");
        return out;
    }
}
