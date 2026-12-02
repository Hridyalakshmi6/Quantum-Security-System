package com.security.auth;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AuthService {

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;

    public AuthService(JdbcClient jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @Transactional
    public Map<String, Object> register(RegisterRequest req, String ip) {
        // BCrypt only uses the first 72 BYTES; reject longer input instead of truncating silently.
        if (req.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("password must be at most 72 bytes");
        }

        // Serialise registrations so two simultaneous "first users" cannot both become ADMIN.
        jdbc.sql("LOCK TABLE users IN EXCLUSIVE MODE").update();

        long existing = jdbc.sql("SELECT count(*) FROM users").query(Long.class).single();
        String role = existing == 0 ? "ADMIN" : "EMPLOYEE";   // chosen by the server, never by the client

        long id = jdbc.sql("""
                INSERT INTO users (username, email, password_hash)
                VALUES (:u, :e, :p) RETURNING id""")
                .param("u", req.username())
                .param("e", req.email())
                .param("p", encoder.encode(req.password()))
                .query(Long.class).single();

        jdbc.sql("""
                INSERT INTO user_roles (user_id, role_id)
                SELECT CAST(:id AS BIGINT), r.id FROM roles r WHERE r.name = :role""")
                .param("id", id).param("role", role).update();

        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details, ip_address)
                VALUES (:id, 'USER_REGISTERED', 'USER', CAST(:tid AS VARCHAR),
                        CAST(:d AS JSONB), CAST(:ip AS INET))""")
                .param("id", id).param("tid", String.valueOf(id))
                .param("d", "{\"role\":\"" + role + "\"}")   // role is a fixed constant, safe to embed
                .param("ip", ip).update();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("username", req.username());
        out.put("role", role);
        return out;
    }
}
