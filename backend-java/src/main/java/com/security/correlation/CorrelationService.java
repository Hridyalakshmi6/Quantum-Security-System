package com.security.correlation;

import com.security.correlation.RiskCalculator.Action;
import com.security.correlation.RiskCalculator.Event;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Scores a user's recent security events, raises alerts, and restricts the account at RESTRICT. */
@Service
public class CorrelationService {

    // Must match the RiskCalculator window (15 minutes by default).
    private static final int WINDOW_MINUTES = 15;

    public record Result(double score, Action action, boolean alertRaised) {
    }

    private final JdbcClient jdbc;
    private final org.springframework.context.ApplicationEventPublisher publisher;
    private final RiskCalculator calculator = new RiskCalculator();

    public CorrelationService(JdbcClient jdbc, org.springframework.context.ApplicationEventPublisher publisher) {
        this.publisher = publisher;
        this.jdbc = jdbc;
    }

    @Transactional
    public Result evaluate(long userId, UUID sessionId) {
        List<Event> events = jdbc.sql("""
                SELECT event_type, risk_score, created_at FROM security_events
                WHERE user_id = :u AND status <> 'RESOLVED'
                  AND created_at > now() - (CAST(:m AS INTEGER) * interval '1 minute')""")
                .param("u", userId).param("m", WINDOW_MINUTES)
                .query((rs, n) -> new Event(rs.getString("event_type"), rs.getInt("risk_score"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();

        double score = calculator.score(events, Instant.now());
        Action action = calculator.action(score);
        boolean raised = action != Action.NORMAL && raiseAlertIfNew(userId, sessionId, action, score);
        if (raised && action == Action.RESTRICT) {
            restrict(userId, score);
            publisher.publishEvent(new RestrictionAlert(userId, score));
        }
        return new Result(score, action, raised);
    }

    private boolean raiseAlertIfNew(long userId, UUID sessionId, Action action, double score) {
        // Levels at or above the current one. Fixed constants only, never user input.
        String atOrAbove = switch (action) {
            case WARNING -> "'WARNING','REAUTHENTICATE','RESTRICT'";
            case REAUTHENTICATE -> "'REAUTHENTICATE','RESTRICT'";
            case RESTRICT -> "'RESTRICT'";
            default -> throw new IllegalArgumentException("no alert for " + action);
        };
        long recent = jdbc.sql("SELECT count(*) FROM alerts WHERE user_id = :u AND status <> 'RESOLVED' "
                + "AND created_at > now() - (CAST(:m AS INTEGER) * interval '1 minute') "
                + "AND level IN (" + atOrAbove + ")")
                .param("u", userId).param("m", WINDOW_MINUTES)
                .query(Long.class).single();
        if (recent > 0) {
            return false;   // same or higher level already raised and not yet resolved
        }

        double rounded = Math.round(score * 100.0) / 100.0;
        String message = String.format(Locale.ROOT, "Risk score %.1f: %s", score, action);
        jdbc.sql("""
                INSERT INTO alerts (user_id, session_id, level, risk_score, message)
                VALUES (:u, CAST(:sid AS UUID), :level, CAST(:score AS NUMERIC), :msg)""")
                .param("u", userId).param("sid", sessionId).param("level", action.name())
                .param("score", rounded).param("msg", message)
                .update();
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details)
                VALUES (:u, 'ALERT_RAISED', 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('level', CAST(:level AS TEXT), 'score', CAST(:score AS NUMERIC)))""")
                .param("u", userId).param("tid", String.valueOf(userId)).param("level", action.name())
                .param("score", rounded)
                .update();
        return true;
    }

    private void restrict(long userId, double score) {
        boolean isAdmin = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                               WHERE ur.user_id = :u AND r.name = 'ADMIN')""")
                .param("u", userId).query(Boolean.class).single();
        if (isAdmin) {
            long otherAdmins = jdbc.sql("""
                    SELECT count(*) FROM users u
                    JOIN user_roles ur ON ur.user_id = u.id JOIN roles r ON r.id = ur.role_id
                    WHERE r.name = 'ADMIN' AND u.status = 'ACTIVE' AND u.id <> :u""")
                    .param("u", userId).query(Long.class).single();
            if (otherAdmins == 0) {
                audit(userId, "RESTRICT_SKIPPED_LAST_ADMIN", score);   // nobody could restore the account
                return;
            }
        }
        double rounded = Math.round(score * 100.0) / 100.0;
        String reason = String.format(Locale.ROOT, "risk score %.1f reached the restrict level", score);
        jdbc.sql("UPDATE users SET status = 'RESTRICTED' WHERE id = :u AND status = 'ACTIVE'")
                .param("u", userId).update();
        jdbc.sql("UPDATE sessions SET status = 'RESTRICTED', restriction_reason = :r "
                + "WHERE user_id = :u AND status = 'ACTIVE'")
                .param("u", userId).param("r", reason).update();
        audit(userId, "SESSION_RESTRICTED", rounded);
    }

    private void audit(long userId, String action, double score) {
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details)
                VALUES (:u, :a, 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('score', CAST(:s AS NUMERIC)))""")
                .param("u", userId).param("a", action)
                .param("tid", String.valueOf(userId)).param("s", score).update();
    }
}
