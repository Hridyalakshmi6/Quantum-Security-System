package com.security.rbac;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Simulated shared resources: nothing real is read or modified. Permissions are enforced in SecurityConfig. */
@RestController
@RequestMapping("/api/resources")
public class ResourceController {

    @GetMapping
    public Map<String, Object> read() {
        return Map.of("resources", List.of("report-q3", "shared-config"), "simulated", true);
    }

    @PostMapping
    public Map<String, Object> write() {
        return Map.of("status", "written", "simulated", true);
    }
}
