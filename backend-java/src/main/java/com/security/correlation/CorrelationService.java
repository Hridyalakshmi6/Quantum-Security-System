package com.security.correlation;

import com.security.correlation.RiskCalculator.Action;
import com.security.correlation.RiskCalculator.Event;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Scores a user's recent security events and raises an alert when the response level goes up. */
@Service
public class CorrelationService {

    // Must match the RiskCalculator window (15 minutes by default).
    private static final int WINDOW_MINUTES = 15;

    public record Result(double score, Action action, boolean alertRaised) {
    }

    private final JdbcClient jdbc;
    private final RiskCalculator calculator = new RiskCalculator();

    public CorrelationService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Result evaluate(long userId, UUID sessionId) {
        List<Event> events = jdbc.sql("""
                SELECT event_type, risk_score, created_at FROM security_events
                WHERE user_id = :u AND created_at > now() - (CAST(:m AS INTEGER) * interval '1 minute')""")
                .param("u", userId).param("m", WINDOW_MINUTES)
                .query((rs, n) -> new Event(rs.getString("event_type"), rs.getInt("risk_score"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();

        double score = calculator.score(events, Instant.now());
        Action action = calculator.action(score);
        boolean raised = action != Action.NORMAL && raiseAlertIfNew(userId, sessionId, action, score);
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
        long recent = jdbc.sql("SELECT count(*) FROM alerts WHERE user_id = :u "
                + "AND created_at > now() - (CAST(:m AS INTEGER) * interval '1 minute') "
                + "AND level IN (" + atOrAbove + ")")
                .param("u", userId).param("m", WINDOW_MINUTES)
                .query(Long.class).single();
        if (recent > 0) {
            return false;   // same or higher level already raised in this window
        }

        String message = String.format(Locale.ROOT, "Risk score %.1f: %s", score, action);
        jdbc.sql("""
                INSERT INTO alerts (user_id, session_id, level, risk_score, message)
                VALUES (:u, CAST(:sid AS UUID), :level, CAST(:score AS NUMERIC), :msg)""")
                .param("u", userId).param("sid", sessionId).param("level", action.name())
                .param("score", Math.round(score * 100.0) / 100.0).param("msg", message)
                .update();
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details)
                VALUES (:u, 'ALERT_RAISED', 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('level', CAST(:level AS TEXT), 'score', CAST(:score AS NUMERIC)))""")
                .param("u", userId).param("tid", String.valueOf(userId)).param("level", action.name())
                .param("score", Math.round(score * 100.0) / 100.0)
                .update();
        return true;
    }
}
