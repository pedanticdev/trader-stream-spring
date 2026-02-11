package com.fintech.trading.gcstress.domain.port;

import com.fintech.trading.gcstress.domain.model.GCMetrics;
import com.fintech.trading.gcstress.domain.model.MemoryPoolMetrics;

/**
 * Port for collecting GC and memory metrics.
 *
 * <p>Abstracts JMX/Micrometer implementation details from the domain layer.</p>
 */
public interface MetricsCollector {

    /**
     * Capture current GC metrics.
     *
     * @return Snapshot of current GC state
     */
    GCMetrics captureGCMetrics();

    /**
     * Capture per-pool memory metrics.
     *
     * @return Metrics for Eden, Survivor, Old, Humongous, Metaspace, CodeCache, DirectMemory
     */
    MemoryPoolMetrics capturePoolMetrics();

    /**
     * Get current allocation rate in bytes per second.
     * Calculated from deltas between snapshots.
     *
     * @return Allocation rate or 0 if not available
     */
    long getAllocationRateBytesPerSec();

    /**
     * Get the detected GC collector type.
     *
     * @return Collector name (e.g., "G1", "C4", "ZGC", "Shenandoah")
     */
    String getCollectorType();

    /**
     * Get cluster identifier for this instance.
     *
     * @return Cluster name (e.g., "c4", "g1", "local")
     */
    String getCluster();

    /**
     * Get instance identifier.
     *
     * @return Instance name (e.g., "c4-1", "g1-2")
     */
    String getInstance();
}
