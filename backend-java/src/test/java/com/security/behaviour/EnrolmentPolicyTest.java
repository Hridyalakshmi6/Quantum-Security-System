package com.security.behaviour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnrolmentPolicyTest {

    @Test
    void samplesAreCappedAtTwoHundred() {
        assertEquals(200, EnrolmentPolicy.MAX_GENUINE_SAMPLES);
        assertFalse(EnrolmentPolicy.sampleCapReached(EnrolmentPolicy.MAX_GENUINE_SAMPLES - 1));
        assertTrue(EnrolmentPolicy.sampleCapReached(EnrolmentPolicy.MAX_GENUINE_SAMPLES));
        assertTrue(EnrolmentPolicy.sampleCapReached(EnrolmentPolicy.MAX_GENUINE_SAMPLES + 1));
    }

    @Test
    void needsEnoughOwnSamplesFirst() {
        assertNotNull(EnrolmentPolicy.blockReason(0, 5));
        assertNotNull(EnrolmentPolicy.blockReason(EnrolmentPolicy.MIN_GENUINE_SAMPLES - 1, 5));
    }

    @Test
    void needsEnoughOtherUsersAsImpostors() {
        int enough = EnrolmentPolicy.MIN_GENUINE_SAMPLES;
        assertNotNull(EnrolmentPolicy.blockReason(enough, 0));
        assertNotNull(EnrolmentPolicy.blockReason(enough, EnrolmentPolicy.MIN_IMPOSTOR_USERS - 1));
    }

    @Test
    void allowsTrainingWhenBothGatesAreMet() {
        assertNull(EnrolmentPolicy.blockReason(EnrolmentPolicy.MIN_GENUINE_SAMPLES,
                EnrolmentPolicy.MIN_IMPOSTOR_USERS));
        assertNull(EnrolmentPolicy.blockReason(EnrolmentPolicy.MIN_GENUINE_SAMPLES + 20, 10));
    }

    @Test
    void reasonReportsHowManySamplesAreMissing() {
        String reason = EnrolmentPolicy.blockReason(EnrolmentPolicy.MIN_GENUINE_SAMPLES - 4, 9);
        assertEquals("type 4 more samples (36/40)", reason);
    }
}
