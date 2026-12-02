package com.security.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,64}$", message = "must be 3-64 letters, digits, underscore or hyphen") String username,

        @NotBlank @Email @Size(max = 254) String email,

        @NotBlank @Size(min = 10, max = 72, message = "must be 10-72 characters") String password) {

    @Override
    public String toString() { // never print the password
        return "RegisterRequest[username=" + username + "]";
    }
}