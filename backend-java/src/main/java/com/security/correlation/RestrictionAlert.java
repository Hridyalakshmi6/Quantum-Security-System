package com.security.correlation;

/** Published when an account reaches the RESTRICT level. */
public record RestrictionAlert(long userId, double score) {
}
