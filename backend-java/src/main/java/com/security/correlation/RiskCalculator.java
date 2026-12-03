package com.security.correlation;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Turns recent security events into a bounded 0-100 risk score and a response level. */
public final class RiskCalculator {

    public record Event(String type, int riskScore, Instant at) {
        public Event {
            if (type == null || type.isBlank()) {
                throw new IllegalArgumentException("type is required");
            }
            if (riskScore < 0 || riskScore > 100) {
                throw new IllegalArgumentException("riskScore must be 0-100");
            }
            if (at == null) {
                throw new IllegalArgumentException("time is required");
            }
        }
    }

    public enum Action { NORMAL, WARNING, REAUTHENTICATE, RESTRICT }

    private static final double TOTAL_CAP = 100.0;

    private final Duration window;
    private final double repeatFactor;
    private final double perTypeCap;

    /** Initial design values; calibrated during testing. */
    public RiskCalculator() {
        this(Duration.ofMinutes(15), 0.5, 60.0);
    }

    public RiskCalculator(Duration window, double repeatFactor, double perTypeCap) {
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("window must be positive");
        }
        if (repeatFactor < 0 || repeatFactor > 1) {
            throw new IllegalArgumentException("repeatFactor must be between 0 and 1");
        }
        if (perTypeCap <= 0 || perTypeCap > TOTAL_CAP) {
            throw new IllegalArgumentException("perTypeCap must be in (0, 100]");
        }
        this.window = window;
        this.repeatFactor = repeatFactor;
        this.perTypeCap = perTypeCap;
    }

    public double score(Collection<Event> events, Instant now) {
        long windowMs = window.toMillis();
        Map<String, List<Double>> byType = new HashMap<>();
        for (Event e : events) {
            long ageMs = Math.max(0, Duration.between(e.at(), now).toMillis());   // future events count as new
            if (ageMs >= windowMs) {
                continue;
            }
            double weight = 1.0 - (double) ageMs / windowMs;                        // linear decay
            byType.computeIfAbsent(e.type(), k -> new ArrayList<>()).add(e.riskScore() * weight);
        }
        double total = 0;
        for (List<Double> points : byType.values()) {
            points.sort(Comparator.reverseOrder());   // strongest first, so the result ignores input order
            double typeSum = 0;
            double factor = 1.0;
            for (double p : points) {
                typeSum += p * factor;
                factor *= repeatFactor;               // repeats of the same type count less and less
            }
            total += Math.min(typeSum, perTypeCap);
        }
        return Math.min(total, TOTAL_CAP);
    }

    public Action action(double score) {
        if (score >= 70) {
            return Action.RESTRICT;
        }
        if (score >= 50) {
            return Action.REAUTHENTICATE;
        }
        if (score >= 30) {
            return Action.WARNING;
        }
        return Action.NORMAL;
    }
}
