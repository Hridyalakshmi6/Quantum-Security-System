package com.security.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Size(max = 128) String password) {

    @Override
    public String toString() {   // never print the password
        return "LoginRequest[username=" + username + "]";
    }
}
