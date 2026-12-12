package com.security.behaviour;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Re-authentication for retraining: the logged-in user must also supply their account password. */
public record EnrolmentTrainRequest(
        @NotBlank @Size(max = 128) String password) {

    @Override
    public String toString() {   // never print the password
        return "EnrolmentTrainRequest[password=***]";
    }
}
