package com.fintech.trading.gcstress.domain.model;

/**
 * Phases of a GC stress test.
 *
 * <p>Tests follow a structured lifecycle:</p>
 * <ol>
 *   <li>WARMUP - Let JVM reach steady state, JIT compilation completes</li>
 *   <li>MEASUREMENT - Active metrics collection</li>
 *   <li>COOLDOWN - Cleanup and final measurements</li>
 * </ol>
 */
public enum TestPhase {
    /**
     * Warmup phase - JVM reaches steady state.
     * Metrics from this phase are not counted in results.
     */
    WARMUP("Warmup"),

    /**
     * Measurement phase - active load testing with metrics collection.
     */
    MEASUREMENT("Measurement"),

    /**
     * Cooldown phase - cleanup and final GC cycles.
     */
    COOLDOWN("Cooldown");

    private final String displayName;

    TestPhase(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
