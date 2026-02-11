package com.fintech.trading.gcstress.domain.model;

import java.time.Duration;

/**
 * Immutable configuration for a GC stress test.
 *
 * <p>Supports both duration-based and request-count-based testing modes.</p>
 */
public record TestConfiguration(
    AllocationMode mode,
    Duration warmupDuration,
    Duration measurementDuration,
    Duration cooldownDuration,
    int concurrentThreads,
    int requestsPerSecond,
    String targetUrl,
    boolean recordGcCauses,
    Long userId,
    String symbol,
    String payWith,
    Double quantity,
    Long timeoutMs
) {
    /**
     * Total test duration including all phases.
     */
    public Duration totalDuration() {
        return warmupDuration.plus(measurementDuration).plus(cooldownDuration);
    }

    /**
     * Check if this is a duration-based test.
     */
    public boolean isDurationBased() {
        return measurementDuration != null && !measurementDuration.isZero();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private AllocationMode mode = new AllocationMode.CrossGenRefs();
        private Duration warmupDuration = Duration.ofSeconds(5);
        private Duration measurementDuration = Duration.ofSeconds(30);
        private Duration cooldownDuration = Duration.ofSeconds(2);
        private int concurrentThreads = 4;
        private int requestsPerSecond = 100;
        private String targetUrl = "http://localhost:8080";
        private boolean recordGcCauses = true;
        private Long userId = 1L;
        private String symbol = "BTC";
        private String payWith = "USD";
        private Double quantity = 0.0001;
        private Long timeoutMs = 30000L;

        public Builder mode(AllocationMode mode) {
            this.mode = mode;
            return this;
        }

        public Builder warmupDuration(Duration warmupDuration) {
            this.warmupDuration = warmupDuration;
            return this;
        }

        public Builder measurementDuration(Duration measurementDuration) {
            this.measurementDuration = measurementDuration;
            return this;
        }

        public Builder cooldownDuration(Duration cooldownDuration) {
            this.cooldownDuration = cooldownDuration;
            return this;
        }

        public Builder concurrentThreads(int concurrentThreads) {
            this.concurrentThreads = concurrentThreads;
            return this;
        }

        public Builder requestsPerSecond(int requestsPerSecond) {
            this.requestsPerSecond = requestsPerSecond;
            return this;
        }

        public Builder targetUrl(String targetUrl) {
            this.targetUrl = targetUrl;
            return this;
        }

        public Builder recordGcCauses(boolean recordGcCauses) {
            this.recordGcCauses = recordGcCauses;
            return this;
        }

        public Builder userId(Long userId) {
            this.userId = userId;
            return this;
        }

        public Builder symbol(String symbol) {
            this.symbol = symbol;
            return this;
        }

        public Builder payWith(String payWith) {
            this.payWith = payWith;
            return this;
        }

        public Builder quantity(Double quantity) {
            this.quantity = quantity;
            return this;
        }

        public Builder timeoutMs(Long timeoutMs) {
            this.timeoutMs = timeoutMs;
            return this;
        }

        public TestConfiguration build() {
            return new TestConfiguration(
                mode, warmupDuration, measurementDuration, cooldownDuration,
                concurrentThreads, requestsPerSecond, targetUrl, recordGcCauses,
                userId, symbol, payWith, quantity, timeoutMs
            );
        }
    }
}
