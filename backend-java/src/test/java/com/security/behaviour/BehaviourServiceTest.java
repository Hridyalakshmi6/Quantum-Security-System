package com.security.behaviour;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BehaviourServiceTest {

    @Test
    void emptyHistoryHasNoFailures() {
        assertEquals(0, BehaviourService.leadingFailures(List.of()));
    }

    @Test
    void newestSuccessResetsTheRun() {
        assertEquals(0, BehaviourService.leadingFailures(List.of(true, false, false)));
    }

    @Test
    void onlyTheLeadingRunCounts() {
        assertEquals(2, BehaviourService.leadingFailures(List.of(false, false, true, false, false, false)));
    }

    @Test
    void longRunsAreCountedInFull() {
        assertEquals(6, BehaviourService.leadingFailures(Collections.nCopies(6, false)));
    }
}
