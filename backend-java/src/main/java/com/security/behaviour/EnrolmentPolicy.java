package com.security.behaviour;

/**
 * Task 2.9: rules for when a user's own enrolment model may be trained and activated.
 * Kept pure so the gate can be unit tested without a database.
 */
final class EnrolmentPolicy {

    static final int MIN_GENUINE_SAMPLES = 40;
    static final int MIN_IMPOSTOR_USERS = 3;
    static final int MAX_IMPOSTOR_SAMPLES_PER_USER = 100;
    static final int MAX_GENUINE_SAMPLES = 200;

    private EnrolmentPolicy() {
    }

    /** New samples are refused at the cap. Old samples are never deleted: that could evict genuine typing. */
    static boolean sampleCapReached(int sampleCount) {
        return sampleCount >= MAX_GENUINE_SAMPLES;
    }

    /** Returns null when training may proceed, otherwise the reason to refuse it. */
    static String blockReason(int genuineSamples, int otherEnrolledUsers) {
        if (genuineSamples < MIN_GENUINE_SAMPLES) {
            return "type " + (MIN_GENUINE_SAMPLES - genuineSamples) + " more samples ("
                    + genuineSamples + "/" + MIN_GENUINE_SAMPLES + ")";
        }
        if (otherEnrolledUsers < MIN_IMPOSTOR_USERS) {
            return "needs at least " + MIN_IMPOSTOR_USERS + " other enrolled users as impostors (have "
                    + otherEnrolledUsers + ")";
        }
        return null;
    }
}
