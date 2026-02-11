package com.fintech.trading.gcstress.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Result of a completed GC stress test.
 */
public record TestResult(
    String testId,
    TestConfiguration configuration,
    Instant startTime,
    Instant endTime,
    Duration duration,
    TestPhase finalPhase,
    long totalRequests,
    long successfulRequests,
    long failedRequests,
    double throughputPerSecond,
    GCMetrics startMetrics,
    GCMetrics endMetrics,
    GCMetrics peakMetrics,
    List<GCMetrics> metricsHistory
) {
    /**
     * Success rate as a percentage (0-100).
     */
    public double successRate() {
        if (totalRequests == 0) return 0;
        return (successfulRequests * 100.0) / totalRequests;
    }

    /**
     * Delta between end and start GC pause time.
     */
    public long gcPauseDeltaMs() {
        return endMetrics.totalPauseTimeMs() - startMetrics.totalPauseTimeMs();
    }

    /**
     * Delta between end and start collection count.
     */
    public long gcCollectionDelta() {
        return endMetrics.totalCollectionCount() - startMetrics.totalCollectionCount();
    }

    /**
     * Calculate throughput in MB/sec based on allocation rate.
     */
    public double allocationThroughputMBPerSec() {
        if (duration.isZero()) return 0;
        return (endMetrics.allocationRateMBPerSec() + startMetrics.allocationRateMBPerSec()) / 2.0;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String testId;
        private TestConfiguration configuration;
        private Instant startTime;
        private Instant endTime;
        private Duration duration;
        private TestPhase finalPhase;
        private long totalRequests;
        private long successfulRequests;
        private long failedRequests;
        private double throughputPerSecond;
        private GCMetrics startMetrics = GCMetrics.EMPTY;
        private GCMetrics endMetrics = GCMetrics.EMPTY;
        private GCMetrics peakMetrics = GCMetrics.EMPTY;
        private List<GCMetrics> metricsHistory = List.of();

        public Builder testId(String testId) { this.testId = testId; return this; }
        public Builder configuration(TestConfiguration configuration) { this.configuration = configuration; return this; }
        public Builder startTime(Instant startTime) { this.startTime = startTime; return this; }
        public Builder endTime(Instant endTime) { this.endTime = endTime; return this; }
        public Builder duration(Duration duration) { this.duration = duration; return this; }
        public Builder finalPhase(TestPhase finalPhase) { this.finalPhase = finalPhase; return this; }
        public Builder totalRequests(long totalRequests) { this.totalRequests = totalRequests; return this; }
        public Builder successfulRequests(long successfulRequests) { this.successfulRequests = successfulRequests; return this; }
        public Builder failedRequests(long failedRequests) { this.failedRequests = failedRequests; return this; }
        public Builder throughputPerSecond(double throughputPerSecond) { this.throughputPerSecond = throughputPerSecond; return this; }
        public Builder startMetrics(GCMetrics startMetrics) { this.startMetrics = startMetrics; return this; }
        public Builder endMetrics(GCMetrics endMetrics) { this.endMetrics = endMetrics; return this; }
        public Builder peakMetrics(GCMetrics peakMetrics) { this.peakMetrics = peakMetrics; return this; }
        public Builder metricsHistory(List<GCMetrics> metricsHistory) { this.metricsHistory = metricsHistory; return this; }

        public TestResult build() {
            return new TestResult(
                testId, configuration, startTime, endTime, duration, finalPhase,
                totalRequests, successfulRequests, failedRequests, throughputPerSecond,
                startMetrics, endMetrics, peakMetrics, metricsHistory
            );
        }
    }
}
