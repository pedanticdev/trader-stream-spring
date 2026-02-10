package com.fintech.trading.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Snapshot of general JVM metrics at a point in time.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JVMMetricsSnapshot {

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
     * Instance identifier.
     */
    private String instance;

    /**
     * JVM version string.
     */
    private String jvmVersion;

    /**
     * Current thread count.
     */
    private int threadCount;

    /**
     * Peak thread count.
     */
    private int peakThreadCount;

    /**
     * Daemon thread count.
     */
    private int daemonThreadCount;

    /**
     * Total started thread count.
     */
    private long totalStartedThreadCount;

    /**
     * Process CPU usage percentage (0-100).
     */
    private double processCpuUsage;

    /**
     * System load average.
     */
    private double systemLoadAverage;

    /**
     * JVM uptime in milliseconds.
     */
    private long uptimeMs;

    /**
     * Heap memory used in bytes.
     */
    private long heapUsed;

    /**
     * Heap memory committed in bytes.
     */
    private long heapCommitted;

    /**
     * Heap memory maximum in bytes.
     */
    private long heapMax;

    /**
     * Non-heap memory used in bytes.
     */
    private long nonHeapUsed;

    /**
     * Non-heap memory committed in bytes.
     */
    private long nonHeapCommitted;
}
