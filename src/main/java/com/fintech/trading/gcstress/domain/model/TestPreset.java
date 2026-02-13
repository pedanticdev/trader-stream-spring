package com.fintech.trading.gcstress.domain.model;

import java.time.Duration;

/**
 * A predefined test configuration for repeatable demonstrations.
 *
 * <p>Presets encapsulate common test scenarios with sensible defaults
 * for showcasing GC differences between collectors.</p>
 *
 * @param id                Unique identifier (e.g., "MARKET_OPEN_SPIKE")
 * @param displayName       Human-readable name
 * @param description       What the preset demonstrates
 * @param category          Grouping: "demo", "stress", "comparison"
 * @param allocationMode    Allocation mode to use
 * @param durationSeconds   Total test duration
 * @param warmupSeconds     Warmup period before measurement
 * @param concurrentThreads Number of concurrent allocation threads
 * @param expectedImpact    Expected impact level: "Low", "Medium", "High"
 */
public record TestPreset(
    String id,
    String displayName,
    String description,
    String category,
    String allocationMode,
    int durationSeconds,
    int warmupSeconds,
    int concurrentThreads,
    String expectedImpact
) {
    /**
     * Convert this preset to a TestConfiguration.
     */
    public TestConfiguration toConfiguration() {
        return TestConfiguration.builder()
            .mode(parseAllocationMode(allocationMode))
            .warmupDuration(Duration.ofSeconds(warmupSeconds))
            .measurementDuration(Duration.ofSeconds(durationSeconds))
            .cooldownDuration(Duration.ofSeconds(2))
            .concurrentThreads(concurrentThreads)
            .requestsPerSecond(100)
            .build();
    }

    private AllocationMode parseAllocationMode(String mode) {
        return switch (mode.toUpperCase()) {
            case "STEADY_LOAD" -> new AllocationMode.SteadyLoad();
            case "PROMOTION_STORM" -> new AllocationMode.PromotionStorm();
            case "FRAGMENTATION" -> new AllocationMode.Fragmentation();
            case "CROSS_GEN_REFS" -> new AllocationMode.CrossGenRefs();
            case "HUMONGOUS" -> new AllocationMode.HumongousObject();
            case "METASPACE_PRESSURE" -> new AllocationMode.MetaspacePressure();
            case "DIRECT_MEMORY" -> new AllocationMode.DirectMemory();
            case "SAFEPOINT_STRESS" -> new AllocationMode.SafepointStress();
            case "GROWING_HEAP" -> new AllocationMode.GrowingHeap();
            default -> new AllocationMode.SteadyLoad();
        };
    }
}
