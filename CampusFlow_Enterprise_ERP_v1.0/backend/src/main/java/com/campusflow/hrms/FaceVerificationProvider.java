package com.campusflow.hrms;

import java.util.UUID;

/**
 * Optional facial verification integration point. CampusFlow ships with no
 * biometric provider enabled. A provider must: perform liveness /
 * anti-spoofing, return only a match decision and score, and never require
 * CampusFlow to keep raw face images. Templates (if a provider needs them)
 * are stored encrypted in biometric_template, linked to a consent record and
 * deleted when consent is withdrawn or retention ends. A failed match only
 * routes the event to manual/QR check-in and human review; it is never
 * treated as proof of absence or misconduct.
 */
public interface FaceVerificationProvider {
    boolean enabled();
    Result verify(UUID subjectId, byte[] liveCapture);

    record Result(boolean matched, double score, boolean livenessPassed, String reviewReason) {}

    FaceVerificationProvider DISABLED = new FaceVerificationProvider() {
        public boolean enabled() { return false; }
        public Result verify(UUID subjectId, byte[] liveCapture) { throw new IllegalStateException("No facial verification provider is configured"); }
    };
}
