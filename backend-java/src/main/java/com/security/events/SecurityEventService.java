package com.security.events;

import com.security.correlation.CorrelationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Writes events in the common security_events schema, then asks the correlation engine to evaluate. */
@Service
public class SecurityEventService {

    private static final Logger log = LoggerFactory.getLogger(SecurityEventService.class);

    private final JdbcClient jdbc;
    private final CorrelationService correlation;

    public SecurityEventService(JdbcClient jdbc, CorrelationService correlation) {
        this.jdbc = jdbc;
        this.correlation = correlation;
    }

    public void record(Long userId, UUID sessionId, String type, String source, String severity,
                       int risk, String description, String method, String path) {
        jdbc.sql("""
                INSERT INTO security_events
                    (user_id, session_id, event_type, source_module, severity, risk_score, description, details)
                VALUES (CAST(:uid AS BIGINT), CAST(:sid AS UUID), :type, :src, :sev, :risk, :desc,
                        jsonb_build_object('method', CAST(:method AS TEXT), 'path', CAST(:path AS TEXT)))""")
                .param("uid", userId).param("sid", sessionId).param("type", type)
                .param("src", source).param("sev", severity).param("risk", risk)
                .param("desc", description).param("method", method).param("path", path)
                .update();
        if (userId != null) {
            try {
                correlation.evaluate(userId, sessionId);
            } catch (RuntimeException e) {
                log.error("correlation failed for user {}", userId, e);   // never break the caller's response
            }
        }
    }
}
