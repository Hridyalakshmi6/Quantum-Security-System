package com.security.rbac;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record RoleChangeRequest(
        @NotBlank @Pattern(regexp = "^[A-Z_]{1,32}$", message = "must be an upper-case role name")
        String role) {
}
