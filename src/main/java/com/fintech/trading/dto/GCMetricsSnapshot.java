package com.fintech.trading.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Snapshot of JVM Garbage Collection metrics at a point in time.
 * Used for real-time monitoring and WebSocket broadcasting.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GCMetricsSnapshot {

    /**
     * Timestamp when this snapshot was captured.
     */
    @Builder.Default
    private Instant timestamp = Instant.now();

    /**
     * Cluster identifier (c4, g1, or local).
     */
    private String cluster;

    /**
     * Instance identifier (e.g., c4-1, g1-2).
     */
    private String instance;

    /**
     * JVM type (azul-c4, eclipse-temurin-g1).
     */
    private String jvmType;

    /**
     * Detected collector type (G1, C4, ZGC, Shenandoah, etc.).
     */
    private String collectorType;

    /**
     * Per-GC collector statistics.
     */
    @Builder.Default
    private List<GCCollectorStats> collectors = List.of();

    /**
     * Total heap memory used in bytes.
     */
    private long heapUsed;

    /**
     * Maximum heap memory in bytes.
     */
    private long heapMax;

    /**
     * Heap usage percentage.
     */
    private double heapUsagePercent;

    /**
     * Total GC pause time in milliseconds.
     */
    private long totalPauseTimeMs;

    /**
     * Total GC collection count.
     */
    private long totalCollectionCount;

    /**
     * SLA violations count (pauses exceeding thresholds).
     */
    @Builder.Default
    private SLAViolations slaViolations = new SLAViolations();

    /**
     * 99th percentile GC pause time in milliseconds.
     */
    private double p99PauseMs;

    /**
     * Maximum GC pause time in milliseconds.
     */
    private double maxPauseMs;

    /**
     * Average GC pause time in milliseconds.
     */
    private double avgPauseMs;

    /**
     * Additional raw metrics for detailed analysis.
     */
    @Builder.Default
    private Map<String, Object> rawMetrics = Map.of();

    // === NEW FIELDS ===

    /**
     * Allocation rate in bytes per second.
     */
    private long allocationRateBytesPerSec;

    /**
     * Allocation rate in MB per second.
     */
    private double allocationRateMBPerSec;

    /**
     * GC cause counts (e.g., "Allocation Failure": 10, "System.gc()": 2).
     */
    @Builder.Default
    private Map<String, Long> gcCauseCounts = Map.of();

    /**
     * Per-pool memory statistics.
     */
    @Builder.Default
    private List<MemoryPoolStats> memoryPools = List.of();

    /**
     * Exact SLA violation counts from histogram.
     */
    @Builder.Default
    private ExactSLACounts exactSLACounts = new ExactSLACounts();

    /**
     * Statistics for a single GC collector.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GCCollectorStats {

        /**
         * Name of the GC collector (e.g., "C4", "G1 Young Generation").
         */
        private String name;

        /**
         * Number of collections performed.
         */
        private long collectionCount;

        /**
         * Total time spent in GC in milliseconds.
         */
        private long collectionTimeMs;

        /**
         * Average pause time in milliseconds.
         */
        private double avgPauseMs;

        /**
         * Maximum pause time in milliseconds.
         */
        private long maxPauseMs;

        /**
         * Last GC pause time in milliseconds.
         */
        private long lastPauseMs;

        /**
         * Cause of the most recent GC (e.g., "Allocation Failure", "System.gc()").
         */
        private String lastGcCause;
    }

    /**
     * SLA violation counts (legacy approximation).
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SLAViolations {

        /**
         * Pauses exceeding 1ms.
         */
        @Builder.Default
        private long exceeds1ms = 0;

        /**
         * Pauses exceeding 10ms.
         */
        @Builder.Default
        private long exceeds10ms = 0;

        /**
         * Pauses exceeding 50ms.
         */
        @Builder.Default
        private long exceeds50ms = 0;

        /**
         * Pauses exceeding 100ms.
         */
        @Builder.Default
        private long exceeds100ms = 0;
    }

    /**
     * Exact SLA violation counts from histogram.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExactSLACounts {

        @Builder.Default
        private long exceeds1ms = 0;

        @Builder.Default
        private long exceeds10ms = 0;

        @Builder.Default
        private long exceeds50ms = 0;

        @Builder.Default
        private long exceeds100ms = 0;

        @Builder.Default
        private long exceeds500ms = 0;

        @Builder.Default
        private long exceeds1000ms = 0;

        /**
         * Calculate an SLA score (0-100, higher is better).
         */
        public double calculateScore() {
            long total = exceeds1ms + exceeds10ms + exceeds50ms + exceeds100ms + exceeds500ms + exceeds1000ms;
            if (total == 0) return 100.0;

            double penalty = (exceeds1ms * 0.1) +
                            (exceeds10ms * 0.5) +
                            (exceeds50ms * 2.0) +
                            (exceeds100ms * 5.0) +
                            (exceeds500ms * 20.0) +
                            (exceeds1000ms * 50.0);

            return Math.max(0, 100.0 - (penalty / total));
        }
    }

    /**
     * Memory pool statistics.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemoryPoolStats {

        /**
         * Pool name (e.g., "G1 Eden Space", "Metaspace").
         */
        private String name;

        /**
         * Pool type ("Heap" or "Non-Heap").
         */
        private String type;

        /**
         * Currently used bytes.
         */
        private long used;

        /**
         * Committed bytes (reserved from OS).
         */
        private long committed;

        /**
         * Maximum bytes.
         */
        private long max;

        /**
         * Usage as percentage of max.
         */
        private double usagePercent;
    }
}
