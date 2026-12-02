package com.security.rbac;

import com.security.auth.AuthUser;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class RoleService {

    private final JdbcClient jdbc;

    public RoleService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Caller must already hold ASSIGN_ROLES (enforced in SecurityConfig). Checks happen before any write. */
    @Transactional
    public Map<String, Object> setRole(AuthUser actor, long targetId, String role, String ip) {
        if (actor.userId() == targetId) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "you cannot change your own role");
        }
        long roleCount = jdbc.sql("SELECT count(*) FROM roles WHERE name = :r")
                .param("r", role).query(Long.class).single();
        if (roleCount == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown role");
        }
        String username = jdbc.sql("SELECT username FROM users WHERE id = :id")
                .param("id", targetId).query(String.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "user not found"));

        String previous = jdbc.sql("""
                SELECT coalesce(string_agg(r.name, ',' ORDER BY r.name), '')
                FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = :id""")
                .param("id", targetId).query(String.class).single();

        jdbc.sql("DELETE FROM user_roles WHERE user_id = :id").param("id", targetId).update();
        jdbc.sql("""
                INSERT INTO user_roles (user_id, role_id, granted_by)
                SELECT CAST(:t AS BIGINT), r.id, CAST(:g AS BIGINT) FROM roles r WHERE r.name = :role""")
                .param("t", targetId).param("g", actor.userId()).param("role", role).update();

        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details, ip_address)
                VALUES (:actor, 'ROLE_CHANGED', 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('from', CAST(:from AS TEXT), 'to', CAST(:to AS TEXT)),
                        CAST(:ip AS INET))""")
                .param("actor", actor.userId()).param("tid", String.valueOf(targetId))
                .param("from", previous).param("to", role).param("ip", ip).update();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", targetId);
        out.put("username", username);
        out.put("role", role);
        return out;
    }
}
