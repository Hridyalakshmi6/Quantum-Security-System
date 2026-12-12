package com.security.auth;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class LoginService {

    static final int MAX_FAILURES = 5;
    static final int LOCK_MINUTES = 15;
    static final int SESSION_HOURS = 8;

    private record UserRow(long id, String username, String hash, String status, boolean locked) {
    }

    /** Outcome of a sensitive-action password check, shared with callers such as model retraining. */
    public enum PasswordOutcome { MATCH, WRONG_PASSWORD, BLOCKED }

    /**
     * Result of {@link #verifyPassword}. {@code lockTriggered} is true only when this particular
     * check incremented the shared failure counter to the lock threshold.
     */
    public record PasswordVerification(PasswordOutcome outcome, boolean lockTriggered) {

        public boolean verified() {
            return outcome == PasswordOutcome.MATCH;
        }

        static PasswordVerification matched() {
            return new PasswordVerification(PasswordOutcome.MATCH, false);
        }

        /** A wrong password whose shared failure counter has just been incremented to {@code failures}. */
        static PasswordVerification wrongPassword(int failures) {
            return new PasswordVerification(PasswordOutcome.WRONG_PASSWORD, failures >= MAX_FAILURES);
        }

        /** The account is missing, inactive or already locked, so no password was checked. */
        static PasswordVerification blocked() {
            return new PasswordVerification(PasswordOutcome.BLOCKED, false);
        }
    }

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final String dummyHash;
    private final SecureRandom random = new SecureRandom();

    public LoginService(JdbcClient jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        // Used to spend the same BCrypt time when the user does not exist or is blocked.
        this.dummyHash = encoder.encode("timing-equaliser-not-a-real-password");
    }

    /** Returns empty on ANY failure. Never throws on bad credentials (counter updates must commit). */
    public Optional<Map<String, Object>> login(String username, String password, String ip, String userAgent) {
        boolean tooLong = password.getBytes(StandardCharsets.UTF_8).length > 72;
        String candidate = tooLong ? "x" : password;

        UserRow u = findUser(username).orElse(null);
        if (u == null) {
            encoder.matches(candidate, dummyHash);
            audit(null, "LOGIN_FAILED", ip, username);
            return Optional.empty();
        }
        if (!"ACTIVE".equals(u.status()) || u.locked()) {
            encoder.matches(candidate, dummyHash);
            audit(u.id(), "LOGIN_BLOCKED", ip, u.username());
            return Optional.empty();
        }
        if (!PasswordCheck.matches(encoder, password, u.hash())) {
            int failures = recordCredentialFailure(u.id());
            audit(u.id(), "LOGIN_FAILED", ip, u.username());
            if (failures >= MAX_FAILURES) {
                audit(u.id(), "ACCOUNT_LOCKED", ip, u.username());
            }
            return Optional.empty();
        }

        clearCredentialFailures(u.id());

        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        String ua = userAgent == null ? "" : userAgent.substring(0, Math.min(userAgent.length(), 255));
        String expires = jdbc.sql("""
                INSERT INTO sessions (user_id, token_hash, ip_address, user_agent, expires_at)
                VALUES (:uid, :h, CAST(:ip AS INET), :ua,
                        now() + (CAST(:hours AS INTEGER) * interval '1 hour'))
                RETURNING expires_at""")
                .param("uid", u.id()).param("h", sha256Hex(token)).param("ip", ip)
                .param("ua", ua).param("hours", SESSION_HOURS)
                .query(String.class).single();
        audit(u.id(), "LOGIN_SUCCESS", ip, u.username());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", token);   // shown once; only its hash is stored
        out.put("expiresAt", expires);
        out.put("username", u.username());
        out.put("roles", roles(u.id()));
        return Optional.of(out);
    }

    /**
     * Verifies the authenticated user's own password for a sensitive action (for example
     * retraining their typing model). Reuses the login failure counter and lockout so guessing
     * through a stolen session is limited in the same way as at login. Never audits or logs
     * the password.
     */
    public PasswordVerification verifyPassword(AuthUser user, String password) {
        UserRow u = findUserById(user.userId()).orElse(null);
        if (u == null || !"ACTIVE".equals(u.status()) || u.locked()) {
            encoder.matches("x", dummyHash);   // spend the same time as a real check
            return PasswordVerification.blocked();
        }
        if (!PasswordCheck.matches(encoder, password, u.hash())) {
            int failures = recordCredentialFailure(u.id());
            return PasswordVerification.wrongPassword(failures);
        }
        clearCredentialFailures(u.id());
        return PasswordVerification.matched();
    }

    public Optional<UsernamePasswordAuthenticationToken> authenticate(String token) {
        Optional<AuthUser> found = jdbc.sql("""
                SELECT s.id AS sid, u.id AS uid, u.username
                FROM sessions s JOIN users u ON u.id = s.user_id
                WHERE s.token_hash = :h AND s.status = 'ACTIVE' AND s.expires_at > now()
                  AND u.status = 'ACTIVE'""")
                .param("h", sha256Hex(token))
                .query((rs, n) -> new AuthUser(rs.getLong("uid"), rs.getString("username"),
                        rs.getObject("sid", UUID.class)))
                .optional();
        if (found.isEmpty()) {
            return Optional.empty();
        }
        AuthUser user = found.get();
        jdbc.sql("UPDATE sessions SET last_seen_at = now() "
                + "WHERE id = :id AND last_seen_at < now() - interval '1 minute'")
                .param("id", user.sessionId()).update();

        List<GrantedAuthority> authorities = new ArrayList<>();
        roles(user.userId()).forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
        permissions(user.userId()).forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
        return Optional.of(new UsernamePasswordAuthenticationToken(user, null, authorities));
    }

    public void logout(AuthUser user, String ip) {
        jdbc.sql("UPDATE sessions SET status = 'REVOKED', revoked_at = now() "
                + "WHERE id = :id AND status <> 'REVOKED'")
                .param("id", user.sessionId()).update();
        audit(user.userId(), "LOGOUT", ip, user.username());
    }

    public Map<String, Object> profile(AuthUser user) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("username", user.username());
        out.put("roles", roles(user.userId()));
        out.put("permissions", permissions(user.userId()));
        return out;
    }

    /** Increments the shared failure counter and locks the account when the limit is reached. */
    private int recordCredentialFailure(long userId) {
        return jdbc.sql("""
                UPDATE users
                SET failed_login_count = failed_login_count + 1,
                    locked_until = CASE WHEN failed_login_count + 1 >= :max
                        THEN now() + (CAST(:mins AS INTEGER) * interval '1 minute')
                        ELSE locked_until END
                WHERE id = :id
                RETURNING failed_login_count""")
                .param("max", MAX_FAILURES).param("mins", LOCK_MINUTES).param("id", userId)
                .query(Integer.class).single();
    }

    private void clearCredentialFailures(long userId) {
        jdbc.sql("UPDATE users SET failed_login_count = 0, locked_until = NULL WHERE id = :id")
                .param("id", userId).update();
    }

    private Optional<UserRow> findUserById(long id) {
        return jdbc.sql("""
                SELECT id, username, password_hash, status,
                       (locked_until IS NOT NULL AND locked_until > now()) AS locked
                FROM users WHERE id = :id""")
                .param("id", id)
                .query((rs, n) -> new UserRow(rs.getLong("id"), rs.getString("username"),
                        rs.getString("password_hash"), rs.getString("status"), rs.getBoolean("locked")))
                .optional();
    }

    private Optional<UserRow> findUser(String username) {
        return jdbc.sql("""
                SELECT id, username, password_hash, status,
                       (locked_until IS NOT NULL AND locked_until > now()) AS locked
                FROM users WHERE lower(username) = lower(:u)""")
                .param("u", username)
                .query((rs, n) -> new UserRow(rs.getLong("id"), rs.getString("username"),
                        rs.getString("password_hash"), rs.getString("status"), rs.getBoolean("locked")))
                .optional();
    }

    private List<String> roles(long userId) {
        return jdbc.sql("SELECT r.name FROM user_roles ur JOIN roles r ON r.id = ur.role_id "
                + "WHERE ur.user_id = :id ORDER BY r.name")
                .param("id", userId).query(String.class).list();
    }

    private List<String> permissions(long userId) {
        return jdbc.sql("SELECT DISTINCT p.name FROM user_roles ur "
                + "JOIN role_permissions rp ON rp.role_id = ur.role_id "
                + "JOIN permissions p ON p.id = rp.permission_id WHERE ur.user_id = :id ORDER BY p.name")
                .param("id", userId).query(String.class).list();
    }

    private void audit(Long actor, String action, String ip, String username) {
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details, ip_address)
                VALUES (CAST(:actor AS BIGINT), :action, 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('username', CAST(:uname AS TEXT)), CAST(:ip AS INET))""")
                .param("actor", actor).param("action", action)
                .param("tid", actor == null ? null : String.valueOf(actor))
                .param("uname", username).param("ip", ip).update();
    }

    static String sha256Hex(String s) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
