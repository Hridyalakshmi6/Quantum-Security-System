package com.security.auth;

import java.util.UUID;

public record AuthUser(long userId, String username, UUID sessionId) {
}
