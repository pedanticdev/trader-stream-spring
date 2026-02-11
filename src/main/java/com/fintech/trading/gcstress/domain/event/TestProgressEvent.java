package com.fintech.trading.gcstress.domain.event;

import com.fintech.trading.gcstress.domain.model.GCMetrics;
import com.fintech.trading.gcstress.domain.model.TestPhase;

import java.time.Instant;

/**
 * Event emitted during test progress.
 */
public record TestProgressEvent(
    String testId,
    TestPhase phase,
    Instant timestamp,
    long completedRequests,
    long totalRequests,
    long successfulRequests,
    long failedRequests,
    double progressPercent,
    GCMetrics currentMetrics,
    String message
) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String testId;
        private TestPhase phase;
        private Instant timestamp = Instant.now();
        private long completedRequests;
        private long totalRequests;
        private long successfulRequests;
        private long failedRequests;
        private double progressPercent;
        private GCMetrics currentMetrics = GCMetrics.EMPTY;
        private String message = "";

        public Builder testId(String testId) { this.testId = testId; return this; }
        public Builder phase(TestPhase phase) { this.phase = phase; return this; }
        public Builder timestamp(Instant timestamp) { this.timestamp = timestamp; return this; }
        public Builder completedRequests(long completedRequests) { this.completedRequests = completedRequests; return this; }
        public Builder totalRequests(long totalRequests) { this.totalRequests = totalRequests; return this; }
        public Builder successfulRequests(long successfulRequests) { this.successfulRequests = successfulRequests; return this; }
        public Builder failedRequests(long failedRequests) { this.failedRequests = failedRequests; return this; }
        public Builder progressPercent(double progressPercent) { this.progressPercent = progressPercent; return this; }
        public Builder currentMetrics(GCMetrics currentMetrics) { this.currentMetrics = currentMetrics; return this; }
        public Builder message(String message) { this.message = message; return this; }

        public TestProgressEvent build() {
            return new TestProgressEvent(
                testId, phase, timestamp, completedRequests, totalRequests,
                successfulRequests, failedRequests, progressPercent, currentMetrics, message
            );
        }
    }
}
