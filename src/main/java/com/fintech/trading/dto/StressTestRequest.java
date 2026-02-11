package com.fintech.trading.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request to start a stress test against a trading endpoint.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StressTestRequest {

    /**
     * Target base URL for the stress test (e.g., http://localhost:8080).
     * If null, defaults to the current instance.
     */
    private String targetUrl;

    /**
     * User ID to use for trade requests.
     */
    private Long userId;

    /**
     * Number of concurrent requests to send.
     * Used for count-based testing when durationSeconds is null.
     */
    @Builder.Default
    private Integer concurrentRequests = 100;

    /**
     * Symbol to buy (e.g., "BTC").
     */
    @Builder.Default
    private String symbol = "BTC";

    /**
     * Symbol to pay with (e.g., "USD").
     */
    @Builder.Default
    private String payWith = "USD";

    /**
     * Quantity to buy per request.
     */
    @Builder.Default
    private Double quantity = 1.0;

    /**
     * Request timeout in milliseconds.
     */
    @Builder.Default
    private Long timeoutMs = 30000L;

    // === NEW FIELDS FOR ENHANCED TESTING ===

    /**
     * Test duration in seconds.
     * If set, overrides concurrentRequests for duration-based testing.
     */
    private Integer durationSeconds;

    /**
     * Warmup duration in seconds before metrics collection.
     * Allows JVM to reach steady state.
     */
    @Builder.Default
    private Integer warmupSeconds = 5;

    /**
     * Maximum concurrent requests (for rate limiting).
     */
    @Builder.Default
    private Integer maxConcurrency = 16;

    /**
     * Requests per second target (for rate-limited testing).
     */
    @Builder.Default
    private Integer requestsPerSecond = 100;

    /**
     * GC allocation mode to use during the test.
     * Options: STEADY_LOAD, PROMOTION_STORM, FRAGMENTATION, CROSS_GEN_REFS,
     *          HUMONGOUS, METASPACE_PRESSURE, DIRECT_MEMORY, SAFEPOINT_STRESS
     */
    @Builder.Default
    private String allocationMode = "CROSS_GEN_REFS";

    /**
     * Whether to record GC causes during the test.
     */
    @Builder.Default
    private Boolean recordGcCauses = true;

    /**
     * Check if this is a duration-based test.
     */
    public boolean isDurationBased() {
        return durationSeconds != null && durationSeconds > 0;
    }
}
