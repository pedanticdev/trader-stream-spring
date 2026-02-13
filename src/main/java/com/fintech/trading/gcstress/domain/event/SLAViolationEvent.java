package com.fintech.trading.gcstress.domain.event;

import java.time.Instant;

/**
 * Event fired when a GC pause exceeds an SLA threshold.
 *
 * <p>Used to notify UI clients in real-time when GC performance
 * degrades beyond acceptable limits.</p>
 *
 * @param testId         Test identifier
 * @param timestamp      When the violation occurred
 * @param thresholdMs    The threshold that was exceeded
 * @param pauseTimeMs    Actual pause duration
 * @param severity       Severity level: "warning", "critical", "severe"
 * @param violationCount Total violations at this threshold
 */
public record SLAViolationEvent(
    String testId,
    Instant timestamp,
    int thresholdMs,
    long pauseTimeMs,
    String severity,
    long violationCount
) {
    /**
     * SLA thresholds with their severity levels.
     */
    public enum Threshold {
        EXCEEDS_10MS(10, "warning"),
        EXCEEDS_50MS(50, "critical"),
        EXCEEDS_100MS(100, "severe"),
        EXCEEDS_500MS(500, "emergency");

        private final int thresholdMs;
        private final String severity;

        Threshold(int thresholdMs, String severity) {
            this.thresholdMs = thresholdMs;
            this.severity = severity;
        }

        public int getThresholdMs() {
            return thresholdMs;
        }

        public String getSeverity() {
            return severity;
        }

        /**
         * Find the highest matching threshold for a pause time.
         */
        public static Threshold fromPauseMs(long pauseMs) {
            Threshold result = null;
            for (Threshold t : values()) {
                if (pauseMs >= t.thresholdMs) {
                    result = t;
                }
            }
            return result;
        }
    }

    /**
     * Create an SLA violation event from a pause duration.
     */
    public static SLAViolationEvent from(String testId, long pauseMs, long violationCount) {
        Threshold threshold = Threshold.fromPauseMs(pauseMs);
        if (threshold == null) {
            return null;
        }
        return new SLAViolationEvent(
            testId,
            Instant.now(),
            threshold.getThresholdMs(),
            pauseMs,
            threshold.getSeverity(),
            violationCount
        );
    }
}
