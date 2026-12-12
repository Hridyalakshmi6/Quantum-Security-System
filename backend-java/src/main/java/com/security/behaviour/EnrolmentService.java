package com.security.behaviour;

import com.security.auth.AuthUser;
import com.security.auth.LoginService;
import com.security.auth.LoginService.PasswordOutcome;
import com.security.auth.LoginService.PasswordVerification;
import com.security.events.SecurityEventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Task 2.9: stores a user's real browser samples and, once there are enough other enrolled
 * users to act as impostors, asks the ML service to train and activate a personal model.
 */
@Service
public class EnrolmentService {

    private static final Logger log = LoggerFactory.getLogger(EnrolmentService.class);

    // Initial design value (not calibrated): a failed retrain password attempt is medium risk.
    private static final int RETRAIN_PASSWORD_FAILED_RISK = 25;

    private record StatusRow(String status, Double threshold, String source, String trainedAt) {
    }

    private final JdbcClient jdbc;
    private final MlAuthClient ml;
    private final LoginService login;
    private final SecurityEventService events;

    public EnrolmentService(JdbcClient jdbc, MlAuthClient ml, LoginService login, SecurityEventService events) {
        this.jdbc = jdbc;
        this.ml = ml;
        this.login = login;
        this.events = events;
    }

    @Transactional
    public Map<String, Object> recordSample(AuthUser user, List<Double> features) {
        // Serialise one user's sample inserts so two concurrent requests cannot exceed the cap.
        jdbc.sql("SELECT id FROM users WHERE id = :u FOR UPDATE")
                .param("u", user.userId()).query(Long.class).single();
        long own = ownSamples(user.userId());
        if (EnrolmentPolicy.sampleCapReached(Math.toIntExact(own))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "sample limit reached: at most " + EnrolmentPolicy.MAX_GENUINE_SAMPLES
                            + " samples are stored per user");
        }
        jdbc.sql("INSERT INTO enrolment_samples (user_id, features) VALUES (:u, CAST(:f AS JSONB))")
                .param("u", user.userId()).param("f", toJson(features)).update();
        jdbc.sql("""
                INSERT INTO behaviour_model_status (user_id, sample_count)
                VALUES (:u, (SELECT count(*) FROM enrolment_samples WHERE user_id = :u))
                ON CONFLICT (user_id) DO UPDATE
                SET sample_count = EXCLUDED.sample_count, updated_at = now()""")
                .param("u", user.userId()).update();
        return status(user);
    }

    public Map<String, Object> status(AuthUser user) {
        long own = ownSamples(user.userId());
        int others = otherEnrolledUsers(user.userId());
        StatusRow row = statusRow(user.userId());
        String reason = EnrolmentPolicy.blockReason(Math.toIntExact(own), others);
        boolean active = row != null && "ACTIVE".equals(row.status());
        String status = active ? "ACTIVE"
                : (own >= EnrolmentPolicy.MIN_GENUINE_SAMPLES && others < EnrolmentPolicy.MIN_IMPOSTOR_USERS
                        ? "INSUFFICIENT_IMPOSTORS" : "PENDING");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sampleCount", own);
        out.put("target", EnrolmentPolicy.MIN_GENUINE_SAMPLES);
        out.put("minimumImpostorUsers", EnrolmentPolicy.MIN_IMPOSTOR_USERS);
        out.put("otherEnrolledUsers", others);
        out.put("status", status);
        out.put("threshold", row == null ? null : row.threshold());
        out.put("trainedAt", row == null ? null : row.trainedAt());
        out.put("modelSource", row == null ? null : row.source());
        out.put("canTrain", reason == null);
        out.put("blockedReason", reason);
        return out;
    }

    public Map<String, Object> train(AuthUser user, String password) {
        // Retraining is a sensitive action: a stolen session alone must not be enough.
        PasswordVerification check = login.verifyPassword(user, password);
        if (!check.verified()) {
            auditRetrainDenied(user);
            if (check.lockTriggered()) {
                auditAccountLocked(user);
            }
            if (check.outcome() == PasswordOutcome.WRONG_PASSWORD) {
                events.record(user.userId(), user.sessionId(), "RETRAIN_PASSWORD_FAILED", "AUTH_ML",
                        "MEDIUM", RETRAIN_PASSWORD_FAILED_RISK,
                        "Model retraining refused: password check failed",
                        "POST", "/api/enrolment/train");
            }
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "password check failed");
        }

        long own = ownSamples(user.userId());
        int others = otherEnrolledUsers(user.userId());
        String reason = EnrolmentPolicy.blockReason(Math.toIntExact(own), others);
        if (reason != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, reason);
        }

        MlAuthClient.TrainResult result;
        try {
            result = ml.train(user.username().toLowerCase(Locale.ROOT),
                    genuineSamples(user.userId()), impostorSamples(user.userId()));
        } catch (RestClientResponseException e) {
            log.error("ML service refused training for user {}: {}", user.userId(), e.getStatusCode());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "training was refused by the ML service");
        } catch (RestClientException e) {
            log.warn("ML service unreachable during training: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "training service unavailable");
        }

        jdbc.sql("""
                INSERT INTO behaviour_model_status
                    (user_id, status, sample_count, impostor_users, threshold, model_source, trained_at)
                VALUES (:u, 'ACTIVE', :n, :imp, CAST(:th AS NUMERIC), :src, now())
                ON CONFLICT (user_id) DO UPDATE SET
                    status = 'ACTIVE', sample_count = EXCLUDED.sample_count,
                    impostor_users = EXCLUDED.impostor_users, threshold = EXCLUDED.threshold,
                    model_source = EXCLUDED.model_source, trained_at = now(), updated_at = now()""")
                .param("u", user.userId()).param("n", (int) own).param("imp", others)
                .param("th", result.threshold()).param("src", result.source()).update();
        audit(user, (int) own, others);
        return status(user);
    }

    private long ownSamples(long userId) {
        return jdbc.sql("SELECT count(*) FROM enrolment_samples WHERE user_id = :u")
                .param("u", userId).query(Long.class).single();
    }

    private int otherEnrolledUsers(long userId) {
        return Math.toIntExact(jdbc.sql("""
                SELECT count(*) FROM (
                    SELECT user_id FROM enrolment_samples
                    WHERE user_id <> :u
                    GROUP BY user_id HAVING count(*) >= :min) t""")
                .param("u", userId).param("min", EnrolmentPolicy.MIN_GENUINE_SAMPLES)
                .query(Long.class).single());
    }

    private StatusRow statusRow(long userId) {
        return jdbc.sql("""
                SELECT status, threshold, model_source, CAST(trained_at AS TEXT) AS trained_at
                FROM behaviour_model_status WHERE user_id = :u""")
                .param("u", userId)
                .query((rs, n) -> new StatusRow(rs.getString("status"),
                        rs.getObject("threshold") instanceof Number d ? d.doubleValue() : null,
                        rs.getString("model_source"), rs.getString("trained_at")))
                .optional().orElse(null);
    }

    private List<List<Double>> genuineSamples(long userId) {
        return jdbc.sql("SELECT features::text AS f FROM enrolment_samples WHERE user_id = :u ORDER BY id")
                .param("u", userId).query(String.class).list()
                .stream().map(this::parse).toList();
    }

    private List<List<Double>> impostorSamples(long userId) {
        return jdbc.sql("""
                SELECT features::text AS f FROM (
                    SELECT features, row_number() OVER (PARTITION BY user_id ORDER BY id) AS rn
                    FROM enrolment_samples
                    WHERE user_id IN (
                        SELECT user_id FROM enrolment_samples
                        WHERE user_id <> :u
                        GROUP BY user_id HAVING count(*) >= :min)
                ) t WHERE rn <= :cap""")
                .param("u", userId)
                .param("min", EnrolmentPolicy.MIN_GENUINE_SAMPLES)
                .param("cap", EnrolmentPolicy.MAX_IMPOSTOR_SAMPLES_PER_USER)
                .query(String.class).list()
                .stream().map(this::parse).toList();
    }

    private void auditRetrainDenied(AuthUser user) {
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details)
                VALUES (:u, 'MODEL_RETRAIN_DENIED', 'USER', CAST(:tid AS VARCHAR), '{}'::jsonb)""")
                .param("u", user.userId()).param("tid", String.valueOf(user.userId())).update();
    }

    private void auditAccountLocked(AuthUser user) {
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details)
                VALUES (:u, 'ACCOUNT_LOCKED', 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('username', CAST(:uname AS TEXT)))""")
                .param("u", user.userId()).param("tid", String.valueOf(user.userId()))
                .param("uname", user.username()).update();
    }

    private void audit(AuthUser user, int samples, int impostorUsers) {
        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, target_type, target_id, details)
                VALUES (:u, 'MODEL_ENROLLED', 'USER', CAST(:tid AS VARCHAR),
                        jsonb_build_object('samples', CAST(:n AS INTEGER),
                                           'impostor_users', CAST(:imp AS INTEGER)))""")
                .param("u", user.userId()).param("tid", String.valueOf(user.userId()))
                .param("n", samples).param("imp", impostorUsers).update();
    }

    private String toJson(List<Double> features) {
        // Stored as a plain JSON number array: only timing values, never text.
        return "[" + String.join(",", features.stream().map(String::valueOf).toList()) + "]";
    }

    private List<Double> parse(String json) {
        String body = json.replace("[", "").replace("]", "").replaceAll("\\s", "");
        if (body.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(body.split(",")).map(Double::valueOf).toList();
    }
}
