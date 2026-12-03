package com.security.correlation;

import com.security.correlation.RiskCalculator.Action;
import com.security.correlation.RiskCalculator.Event;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RiskCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-12-02T12:00:00Z");
    private final RiskCalculator calc = new RiskCalculator();

    private static Event ev(String type, int risk, double minutesAgo) {
        return new Event(type, risk, NOW.minus(Duration.ofSeconds((long) (minutesAgo * 60))));
    }

    @Test
    void noEventsIsZeroAndNormal() {
        assertEquals(0.0, calc.score(List.of(), NOW), 1e-9);
        assertEquals(Action.NORMAL, calc.action(0));
    }

    @Test
    void oneFreshEventKeepsItsPoints() {
        assertEquals(25.0, calc.score(List.of(ev("PERMISSION_DENIED", 25, 0)), NOW), 1e-9);
    }

    @Test
    void repeatsOfTheSameTypeCountHalfAsMuchEachTime() {
        double s = calc.score(List.of(ev("PERMISSION_DENIED", 25, 0), ev("PERMISSION_DENIED", 25, 0)), NOW);
        assertEquals(37.5, s, 1e-9);
        assertEquals(Action.WARNING, calc.action(s));
    }

    @Test
    void oneNoisyTypeIsCappedBelowRestrict() {
        List<Event> many = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            many.add(ev("BEHAVIOUR_MISMATCH", 40, 0));
        }
        double s = calc.score(many, NOW);
        assertEquals(60.0, s, 1e-9);
        assertEquals(Action.REAUTHENTICATE, calc.action(s));
    }

    @Test
    void differentTypesAddUp() {
        double s = calc.score(List.of(ev("BEHAVIOUR_MISMATCH", 40, 0), ev("PERMISSION_DENIED", 25, 0)), NOW);
        assertEquals(65.0, s, 1e-9);
        assertEquals(Action.REAUTHENTICATE, calc.action(s));
    }

    @Test
    void totalIsCappedAtOneHundred() {
        List<Event> events = new ArrayList<>();
        for (String t : List.of("A", "B", "C", "D", "E")) {
            events.add(ev(t, 40, 0));
        }
        double s = calc.score(events, NOW);
        assertEquals(100.0, s, 1e-9);
        assertEquals(Action.RESTRICT, calc.action(s));
    }

    @Test
    void oldEventsDecayAndEventuallyLeaveTheWindow() {
        assertEquals(12.5, calc.score(List.of(ev("PERMISSION_DENIED", 25, 7.5)), NOW), 1e-9);
        assertEquals(0.0, calc.score(List.of(ev("PERMISSION_DENIED", 25, 15)), NOW), 1e-9);
        assertEquals(0.0, calc.score(List.of(ev("PERMISSION_DENIED", 25, 16)), NOW), 1e-9);
    }

    @Test
    void thresholdsMatchThePolicy() {
        assertEquals(Action.NORMAL, calc.action(29.99));
        assertEquals(Action.WARNING, calc.action(30));
        assertEquals(Action.WARNING, calc.action(49.99));
        assertEquals(Action.REAUTHENTICATE, calc.action(50));
        assertEquals(Action.REAUTHENTICATE, calc.action(69.99));
        assertEquals(Action.RESTRICT, calc.action(70));
        assertEquals(Action.RESTRICT, calc.action(100));
    }

    @Test
    void resultDoesNotDependOnEventOrder() {
        List<Event> events = new ArrayList<>(List.of(
                ev("A", 40, 1), ev("A", 25, 3), ev("A", 30, 0), ev("B", 25, 2), ev("B", 40, 6)));
        double expected = calc.score(events, NOW);
        for (int seed = 0; seed < 20; seed++) {
            Collections.shuffle(events, new Random(seed));
            assertEquals(expected, calc.score(events, NOW), 1e-9);
        }
    }

    @Test
    void invalidEventsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Event("X", 101, NOW));
        assertThrows(IllegalArgumentException.class, () -> new Event("X", -1, NOW));
        assertThrows(IllegalArgumentException.class, () -> new Event(" ", 10, NOW));
    }
}
