package com.fintech.trading.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Status of a running or completed stress test.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StressTestStatus {

    /**
     * Unique identifier for this test run.
     */
    private String testId;

    /**
     * Current state of the test.
     */
    @Builder.Default
    private TestState state = TestState.IDLE;

    /**
     * Number of successful requests.
     */
    @Builder.Default
    private int successCount = 0;

    /**
     * Number of failed requests.
     */
    @Builder.Default
    private int failureCount = 0;

    /**
     * Number of dropped requests (backpressure).
     */
    @Builder.Default
    private int droppedCount = 0;

    /**
     * Number of currently active requests.
     */
    @Builder.Default
    private long activeRequests = 0;

    /**
     * Total requests sent.
     */
    @Builder.Default
    private int totalRequests = 0;

    /**
     * Start timestamp.
     */
    private Instant startTime;

    /**
     * End timestamp (null if test is still running).
     */
    private Instant endTime;

    /**
     * Target URL being tested.
     */
    private String targetUrl;

    /**
     * Target cluster identifier (c4, g1, or local).
     */
    private String cluster;

    /**
     * Error message if test failed.
     */
    private String errorMessage;

    /**
     * Calculate duration in seconds. Returns 0 if test hasn't started.
     */
    public long getDurationSeconds() {
        if (startTime == null) {
            return 0;
        }
        Instant end = endTime != null ? endTime : Instant.now();
        return java.time.Duration.between(startTime, end).toSeconds();
    }

    /**
     * Calculate requests per second.
     */
    public double getRequestsPerSecond() {
        long seconds = getDurationSeconds();
        return seconds > 0 ? (double) totalRequests / seconds : 0;
    }

    /**
     * Calculate success rate as percentage.
     */
    public double getSuccessRate() {
        int total = successCount + failureCount;
        return total > 0 ? (successCount * 100.0) / total : 0;
    }

    /**
     * Calculate drop rate as percentage.
     */
    public double getDropRate() {
        int attempted = successCount + failureCount + droppedCount;
        return attempted > 0 ? (droppedCount * 100.0) / attempted : 0;
    }

    /**
     * Test state enumeration.
     */
    public enum TestState {
        IDLE,
        STARTED,
        RUNNING,
        COMPLETED,
        FAILED,
        CANCELLED
    }
}
