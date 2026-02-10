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
     * Additional raw metrics for detailed analysis.
     */
    @Builder.Default
    private Map<String, Object> rawMetrics = Map.of();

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
    }

    /**
     * SLA violation counts.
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
}
