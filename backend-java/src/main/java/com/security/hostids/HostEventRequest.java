package com.security.hostids;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.LinkedHashMap;
import java.util.Map;

/** One user's host activity counts over a window. Field names map to the ML model's feature names. */
public record HostEventRequest(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,64}$") String username,
        @NotNull @Min(0) @Max(10000) Integer failedLogins,
        @NotNull @Min(0) @Max(10000) Integer deniedFileAccess,
        @NotNull @Min(0) @Max(10000) Integer restrictedResourceHits,
        @NotNull @Min(0) @Max(10000) Integer processLaunches,
        @NotNull @Min(0) @Max(10000) Integer suspiciousProcesses,
        @NotNull @Min(0) @Max(10000) Integer configChangeAttempts,
        @NotNull @Min(0) @Max(1) Integer offHours,
        @NotNull @Min(0) @Max(10000) Integer distinctResources) {

    /** The exact body the ML host endpoint expects (snake_case feature names). */
    public Map<String, Integer> toWindow() {
        Map<String, Integer> w = new LinkedHashMap<>();
        w.put("failed_logins", failedLogins);
        w.put("denied_file_access", deniedFileAccess);
        w.put("restricted_resource_hits", restrictedResourceHits);
        w.put("process_launches", processLaunches);
        w.put("suspicious_processes", suspiciousProcesses);
        w.put("config_change_attempts", configChangeAttempts);
        w.put("off_hours", offHours);
        w.put("distinct_resources", distinctResources);
        return w;
    }
}
