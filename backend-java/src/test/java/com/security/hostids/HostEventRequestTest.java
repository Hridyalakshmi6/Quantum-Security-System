package com.security.hostids;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HostEventRequestTest {

    // Must match FEATURES in ml-service/host_detection/event_generator.py
    private static final List<String> MODEL_FEATURES = List.of(
            "failed_logins", "denied_file_access", "restricted_resource_hits", "process_launches",
            "suspicious_processes", "config_change_attempts", "off_hours", "distinct_resources");

    @Test
    void windowUsesExactlyTheModelFeatureNames() {
        HostEventRequest r = new HostEventRequest("emp1", 1, 2, 3, 4, 5, 6, 0, 8);
        assertEquals(MODEL_FEATURES, new ArrayList<>(r.toWindow().keySet()));
    }

    @Test
    void windowCarriesTheValuesInTheRightFields() {
        HostEventRequest r = new HostEventRequest("emp1", 1, 2, 3, 4, 5, 6, 1, 8);
        assertEquals(1, r.toWindow().get("failed_logins"));
        assertEquals(3, r.toWindow().get("restricted_resource_hits"));
        assertEquals(1, r.toWindow().get("off_hours"));
        assertEquals(8, r.toWindow().get("distinct_resources"));
    }
}
