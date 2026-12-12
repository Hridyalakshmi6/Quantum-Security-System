package com.security.behaviour;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnrolmentTrainRequestTest {

    @Test
    void toStringNeverContainsThePassword() {
        EnrolmentTrainRequest req = new EnrolmentTrainRequest("Super-Secret-Pass");
        assertFalse(req.toString().contains("Super-Secret-Pass"));
        assertTrue(req.toString().contains("***"));
    }
}
