package com.security.hostids;

import com.security.events.SecurityEventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class HostEventService {

    private static final Logger log = LoggerFactory.getLogger(HostEventService.class);

    private static final int HOST_RISK = 35;   // initial design value; calibrated during testing

    private final JdbcClient jdbc;
    private final HostIdsClient client;
    private final SecurityEventService events;

    public HostEventService(JdbcClient jdbc, HostIdsClient client, SecurityEventService events) {
        this.jdbc = jdbc;
        this.client = client;
        this.events = events;
    }

    public Map<String, Object> handle(HostEventRequest req) {
        long userId = jdbc.sql("SELECT id FROM users WHERE lower(username) = lower(:u)")
                .param("u", req.username()).query(Long.class).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "user not found"));

        Map<String, Integer> window = req.toWindow();
        HostIdsClient.Verdict v;
        try {
            v = client.predict(window);
        } catch (RestClientResponseException e) {
            log.error("ML service answered {} for a host window", e.getStatusCode());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "host check failed");
        } catch (RestClientException e) {
            log.warn("ML service unreachable: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "host check unavailable");
        }

        StringBuilder json = new StringBuilder("{");   // keys are constants and values are validated integers
        window.forEach((k, val) -> json.append(json.length() > 1 ? "," : "")
                .append('"').append(k).append("\":").append(val));
        json.append('}');
        jdbc.sql("""
                INSERT INTO host_events (user_id, features, score, threshold, flagged)
                VALUES (:u, CAST(:f AS JSONB), CAST(:s AS NUMERIC), CAST(:t AS NUMERIC), :fl)""")
                .param("u", userId).param("f", json.toString())
                .param("s", v.score()).param("t", v.threshold()).param("fl", v.flagged())
                .update();

        if (v.flagged()) {
            events.record(userId, null, "HOST_INTRUSION_SUSPECTED", "HOST_IDS", "HIGH", HOST_RISK,
                    "Host activity window flagged as suspicious", "POST", "/api/host/events");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("username", req.username());
        out.put("flagged", v.flagged());
        out.put("score", v.score());
        out.put("threshold", v.threshold());
        return out;
    }
}
