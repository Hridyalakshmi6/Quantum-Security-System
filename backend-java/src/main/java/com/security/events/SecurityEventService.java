package com.security.events;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Writes events in the common security_events schema. Module 4 will read and correlate them. */
@Service
public class SecurityEventService {

    private final JdbcClient jdbc;

    public SecurityEventService(JdbcClient jdbc) {
        this.jdbc = jdbc;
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
    }
}
