package com.fintech.trading.gcstress.application;

import com.fintech.trading.gcstress.domain.model.GCMetrics;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Aggregates GC metrics over time for trend analysis.
 *
 * <p>Maintains a sliding window of metrics samples for calculating
 * rates, deltas, and peak values.</p>
 */
public class MetricsAggregator {

    private static final int MAX_SAMPLES = 300; // 5 minutes at 1 sample/sec

    private final List<GCMetrics> samples = new ArrayList<>();
    private final int maxSamples;
    private GCMetrics peakMetrics = GCMetrics.EMPTY;

    public MetricsAggregator() {
        this(MAX_SAMPLES);
    }

    public MetricsAggregator(int maxSamples) {
        this.maxSamples = maxSamples;
    }

    /**
     * Add a metrics sample.
     *
     * @param metrics The metrics to add
     */
    public synchronized void addSample(GCMetrics metrics) {
        samples.add(metrics);

        // Trim old samples
        while (samples.size() > maxSamples) {
            samples.removeFirst();
        }

        // Track peak heap usage
        if (metrics.heapUsagePercent() > peakMetrics.heapUsagePercent()) {
            peakMetrics = metrics;
        }

        // Track peak pause time
        if (metrics.maxPauseMs() > peakMetrics.maxPauseMs()) {
            peakMetrics = metrics;
        }
    }

    /**
     * Get all samples in the current window.
     *
     * @return List of metrics samples
     */
    public synchronized List<GCMetrics> getSamples() {
        return List.copyOf(samples);
    }

    /**
     * Get the most recent sample.
     *
     * @return Latest metrics or EMPTY if no samples
     */
    public synchronized GCMetrics getLatest() {
        if (samples.isEmpty()) {
            return GCMetrics.EMPTY;
        }
        return samples.getLast();
    }

    /**
     * Get the peak metrics recorded.
     *
     * @return Metrics at peak heap usage
     */
    public GCMetrics getPeakMetrics() {
        return peakMetrics;
    }

    /**
     * Calculate the average heap usage over the window.
     *
     * @return Average heap usage percent
     */
    public synchronized double getAverageHeapUsage() {
        if (samples.isEmpty()) {
            return 0;
        }
        return samples.stream()
            .mapToDouble(GCMetrics::heapUsagePercent)
            .average()
            .orElse(0);
    }

    /**
     * Calculate the GC pause rate over the window.
     *
     * @return Pause rate in ms/second
     */
    public synchronized double getPauseRate() {
        if (samples.size() < 2) {
            return 0;
        }

        GCMetrics first = samples.getFirst();
        GCMetrics last = samples.getLast();

        long pauseDelta = last.totalPauseTimeMs() - first.totalPauseTimeMs();
        Duration timeDelta = Duration.between(first.timestamp(), last.timestamp());

        if (timeDelta.isZero()) {
            return 0;
        }

        return (pauseDelta * 1000.0) / timeDelta.toMillis();
    }

    /**
     * Calculate the allocation rate over the window.
     *
     * @return Average allocation rate in MB/sec
     */
    public synchronized double getAverageAllocationRate() {
        if (samples.isEmpty()) {
            return 0;
        }
        return samples.stream()
            .mapToDouble(GCMetrics::allocationRateMBPerSec)
            .average()
            .orElse(0);
    }

    /**
     * Get the delta between first and last samples.
     *
     * @return Metrics delta
     */
    public synchronized MetricsDelta getDelta() {
        if (samples.size() < 2) {
            return MetricsDelta.ZERO;
        }

        GCMetrics first = samples.getFirst();
        GCMetrics last = samples.getLast();

        return new MetricsDelta(
            last.totalCollectionCount() - first.totalCollectionCount(),
            last.totalPauseTimeMs() - first.totalPauseTimeMs(),
            Duration.between(first.timestamp(), last.timestamp())
        );
    }

    /**
     * Clear all samples.
     */
    public synchronized void clear() {
        samples.clear();
        peakMetrics = GCMetrics.EMPTY;
    }

    /**
     * Get the number of samples.
     */
    public synchronized int size() {
        return samples.size();
    }

    /**
     * Metrics delta between two points in time.
     */
    public record MetricsDelta(
        long collectionCountDelta,
        long pauseTimeDeltaMs,
        Duration duration
    ) {
        public static final MetricsDelta ZERO = new MetricsDelta(0, 0, Duration.ZERO);

        /**
         * Get the average pause time per collection.
         */
        public double avgPauseMs() {
            if (collectionCountDelta == 0) return 0;
            return (double) pauseTimeDeltaMs / collectionCountDelta;
        }

        /**
         * Get the collection rate (collections per second).
         */
        public double collectionsPerSecond() {
            if (duration.isZero()) return 0;
            return (collectionCountDelta * 1000.0) / duration.toMillis();
        }
    }
}
