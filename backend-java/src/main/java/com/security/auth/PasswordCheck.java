package com.security.auth;

import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;

/**
 * Pure credential helper shared by login and sensitive re-authentication (model retraining).
 * BCrypt only uses the first 72 bytes, so longer input is rejected rather than truncated.
 */
public final class PasswordCheck {

    static final int MAX_BYTES = 72;

    private PasswordCheck() {
    }

    public static boolean matches(PasswordEncoder encoder, String raw, String storedHash) {
        if (raw == null || raw.isEmpty() || storedHash == null) {
            return false;
        }
        if (raw.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return false;
        }
        return encoder.matches(raw, storedHash);
    }
}
