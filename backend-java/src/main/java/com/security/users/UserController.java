package com.security.users;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final JdbcClient jdbc;

    public UserController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Needs USER_READ (enforced in SecurityConfig). Never returns password hashes. */
    @GetMapping
    public List<Map<String, Object>> list() {
        return jdbc.sql("""
                SELECT u.id, u.username, u.email, u.status, CAST(u.created_at AS TEXT) AS created_at,
                       coalesce(string_agg(r.name, ',' ORDER BY r.name), '') AS roles
                FROM users u
                LEFT JOIN user_roles ur ON ur.user_id = u.id
                LEFT JOIN roles r ON r.id = ur.role_id
                GROUP BY u.id ORDER BY u.id""")
                .query((rs, n) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("username", rs.getString("username"));
                    m.put("email", rs.getString("email"));
                    m.put("status", rs.getString("status"));
                    m.put("createdAt", rs.getString("created_at"));
                    String roles = rs.getString("roles");
                    m.put("roles", roles.isEmpty() ? List.of() : List.of(roles.split(",")));
                    return m;
                }).list();
    }
}
