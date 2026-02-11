package com.fintech.trading.gcstress.domain.model;

/**
 * Per-pool memory metrics for detailed GC analysis.
 *
 * <p>Tracks memory usage across different heap generations and regions.</p>
 */
public record MemoryPoolMetrics(
    PoolMetrics eden,
    PoolMetrics survivor,
    PoolMetrics old,
    PoolMetrics humongous,
    PoolMetrics metaspace,
    PoolMetrics codeCache,
    PoolMetrics directMemory
) {
    /**
     * Metrics for a single memory pool.
     *
     * @param name           Pool name (e.g., "G1 Eden Space", "PS Old Gen")
     * @param type           Pool type ("Heap" or "Non-Heap")
     * @param used           Currently used bytes
     * @param committed      Committed bytes (reserved from OS)
     * @param max            Maximum bytes (may be undefined for some pools)
     * @param usagePercent   Usage as percentage of max
     */
    public record PoolMetrics(
        String name,
        String type,
        long used,
        long committed,
        long max,
        double usagePercent
    ) {
        public static final PoolMetrics EMPTY = new PoolMetrics("", "", 0, 0, 0, 0);

        public boolean isDefined() {
            return !name.isEmpty();
        }
    }

    public static final MemoryPoolMetrics EMPTY = new MemoryPoolMetrics(
        PoolMetrics.EMPTY, PoolMetrics.EMPTY, PoolMetrics.EMPTY,
        PoolMetrics.EMPTY, PoolMetrics.EMPTY, PoolMetrics.EMPTY, PoolMetrics.EMPTY
    );
}
