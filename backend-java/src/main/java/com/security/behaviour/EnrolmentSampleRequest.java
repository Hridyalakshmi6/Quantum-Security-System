package com.security.behaviour;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** One enrolment sample: the same 21 timing values as a live typing window (seconds). */
public record EnrolmentSampleRequest(
        @NotNull @Size(min = 21, max = 21, message = "must contain exactly 21 timing values")
        List<@NotNull @DecimalMin("-10") @DecimalMax("120") Double> features) {

    @Override
    public String toString() {
        return "EnrolmentSampleRequest[" + (features == null ? 0 : features.size()) + " values]";
    }
}
