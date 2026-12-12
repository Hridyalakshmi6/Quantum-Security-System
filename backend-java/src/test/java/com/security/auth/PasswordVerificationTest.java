package com.security.auth;

import com.security.auth.LoginService.PasswordOutcome;
import com.security.auth.LoginService.PasswordVerification;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordVerificationTest {

    @Test
    void matchIsVerifiedAndDoesNotLock() {
        PasswordVerification result = PasswordVerification.matched();
        assertEquals(PasswordOutcome.MATCH, result.outcome());
        assertTrue(result.verified());
        assertFalse(result.lockTriggered());
    }

    @Test
    void blockedIsNotVerifiedAndDoesNotLock() {
        PasswordVerification result = PasswordVerification.blocked();
        assertEquals(PasswordOutcome.BLOCKED, result.outcome());
        assertFalse(result.verified());
        assertFalse(result.lockTriggered());
    }

    @Test
    void wrongPasswordBelowTheLimitDoesNotLock() {
        PasswordVerification result = PasswordVerification.wrongPassword(LoginService.MAX_FAILURES - 1);
        assertEquals(PasswordOutcome.WRONG_PASSWORD, result.outcome());
        assertFalse(result.verified());
        assertFalse(result.lockTriggered());
    }

    @Test
    void wrongPasswordAtTheLimitTriggersTheLock() {
        PasswordVerification result = PasswordVerification.wrongPassword(LoginService.MAX_FAILURES);
        assertFalse(result.verified());
        assertTrue(result.lockTriggered());
    }

    @Test
    void furtherFailuresStillReportTheLock() {
        assertTrue(PasswordVerification.wrongPassword(LoginService.MAX_FAILURES + 1).lockTriggered());
    }
}
