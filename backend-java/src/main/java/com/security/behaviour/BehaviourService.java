package com.security.behaviour;

import com.security.auth.AuthUser;
import com.security.events.SecurityEventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class BehaviourService {

    private static final Logger log = LoggerFactory.getLogger(BehaviourService.class);

    // Initial design values; calibrated during testing.
    static final int WINDOWS_PER_EVENT = 3;
    private static final int MISMATCH_RISK = 40;

    private final JdbcClient jdbc;
    private final MlAuthClient ml;
    private final SecurityEventService events;

    public BehaviourService(JdbcClient jdbc, MlAuthClient ml, SecurityEventService events) {
        this.jdbc = jdbc;
        this.ml = ml;
        this.events = events;
    }

    public void handleWindow(AuthUser user, List<Double> features) {
        MlAuthClient.Verdict v;
        try {
            v = ml.predict(user.username().toLowerCase(Locale.ROOT), features);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "no behavioural model is enrolled for this user");
            }
            log.error("ML service answered {} for user {}", e.getStatusCode(), user.userId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "behavioural check failed");
        } catch (RestClientException e) {
            log.warn("ML service unreachable: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "behavioural check unavailable");
        }

        jdbc.sql("""
                INSERT INTO authentication_logs (user_id, session_id, score, threshold, matched)
                VALUES (:u, CAST(:s AS UUID), CAST(:sc AS NUMERIC), CAST(:th AS NUMERIC), :m)""")
                .param("u", user.userId()).param("s", user.sessionId())
                .param("sc", v.score()).param("th", v.threshold()).param("m", v.match())
                .update();

        if (!v.match()) {
            List<Boolean> recent = jdbc.sql(
                    "SELECT matched FROM authentication_logs WHERE user_id = :u ORDER BY id DESC LIMIT 1000")
                    .param("u", user.userId()).query(Boolean.class).list();
            int streak = leadingFailures(recent);
            if (streak > 0 && streak % WINDOWS_PER_EVENT == 0) {
                events.record(user.userId(), user.sessionId(), "BEHAVIOUR_MISMATCH", "AUTH_ML", "HIGH",
                        MISMATCH_RISK, "Typing did not match the registered user for " + streak
                                + " consecutive windows", "POST", "/api/auth/keystrokes");
            }
        }
    }

    /** Length of the run of failed windows at the head of a newest-first list. */
    static int leadingFailures(List<Boolean> newestFirst) {
        int n = 0;
        for (Boolean matched : newestFirst) {
            if (matched) {
                break;
            }
            n++;
        }
        return n;
    }
}
