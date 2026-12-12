package com.security.auth;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordCheckTest {

    // Always says yes, so the guards (null, empty, over-long) must reject before encoding runs.
    private static final PasswordEncoder ALWAYS = new PasswordEncoder() {
        @Override
        public String encode(CharSequence rawPassword) {
            return "hash";
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            return true;
        }
    };

    private final PasswordEncoder bcrypt = new BCryptPasswordEncoder(4);

    @Test
    void acceptsTheCorrectPassword() {
        String hash = bcrypt.encode("correct horse");
        assertTrue(PasswordCheck.matches(bcrypt, "correct horse", hash));
    }

    @Test
    void rejectsTheWrongPassword() {
        String hash = bcrypt.encode("correct horse");
        assertFalse(PasswordCheck.matches(bcrypt, "wrong horse", hash));
    }

    @Test
    void rejectsNullEmptyAndMissingHash() {
        assertFalse(PasswordCheck.matches(ALWAYS, null, "hash"));
        assertFalse(PasswordCheck.matches(ALWAYS, "", "hash"));
        assertFalse(PasswordCheck.matches(ALWAYS, "anything", null));
    }

    @Test
    void rejectsInputLongerThanBcryptUses() {
        String tooLong = "x".repeat(PasswordCheck.MAX_BYTES + 1);
        assertFalse(PasswordCheck.matches(ALWAYS, tooLong, "hash"));
    }
}
