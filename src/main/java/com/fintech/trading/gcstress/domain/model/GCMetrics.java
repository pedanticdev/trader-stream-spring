package com.fintech.trading.gcstress.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Enhanced GC metrics with allocation rate, GC causes, and per-pool tracking.
 *
 * <p>This is a domain model that captures all GC-related metrics at a point in time.</p>
 */
public record GCMetrics(
    Instant timestamp,
    String cluster,
    String instance,
    String collectorType,

    // Heap metrics
    long heapUsed,
    long heapMax,
    double heapUsagePercent,

    // Per-pool metrics
    MemoryPoolMetrics poolMetrics,

    // GC timing
    long totalPauseTimeMs,
    long totalCollectionCount,
    double p99PauseMs,
    double p999PauseMs,
    double maxPauseMs,
    double avgPauseMs,

    // Allocation rate
    long allocationRateBytesPerSec,
    double allocationRateMBPerSec,

    // GC causes - key for C4 vs G1 analysis
    Map<String, Long> gcCauseCounts,

    // Exact SLA counts
    SLACounts slaCounts,

    // Per-collector stats
    List<CollectorStats> collectors
) {
    /**
     * Statistics for a single GC collector.
     *
     * @param name             Collector name (e.g., "G1 Young Generation", "C4")
     * @param collectionCount  Number of collections performed
     * @param collectionTimeMs Total time spent in GC
     * @param avgPauseMs       Average pause time
     * @param lastPauseMs      Most recent pause duration
     * @param lastGcCause      Cause of most recent GC
     */
    public record CollectorStats(
        String name,
        long collectionCount,
        long collectionTimeMs,
        double avgPauseMs,
        long lastPauseMs,
        String lastGcCause
    ) {}

    /**
     * Exact SLA violation counts.
     *
     * @param exceeds1ms    Pauses exceeding 1ms
     * @param exceeds10ms   Pauses exceeding 10ms
     * @param exceeds50ms   Pauses exceeding 50ms
     * @param exceeds100ms  Pauses exceeding 100ms
     * @param exceeds500ms  Pauses exceeding 500ms
     * @param exceeds1000ms Pauses exceeding 1000ms
     */
    public record SLACounts(
        long exceeds1ms,
        long exceeds10ms,
        long exceeds50ms,
        long exceeds100ms,
        long exceeds500ms,
        long exceeds1000ms
    ) {
        public static final SLACounts EMPTY = new SLACounts(0, 0, 0, 0, 0, 0);

        /**
         * Calculate an SLA score (0-100, higher is better).
         * Penalizes longer pauses more heavily.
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

    public static final GCMetrics EMPTY = new GCMetrics(
        Instant.now(), "", "", "",
        0, 0, 0,
        MemoryPoolMetrics.EMPTY,
        0, 0, 0, 0, 0, 0,
        0, 0,
        Map.of(),
        SLACounts.EMPTY,
        List.of()
    );
}
