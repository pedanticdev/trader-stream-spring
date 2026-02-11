package com.fintech.trading.gcstress.domain.port;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;

/**
 * Strategy interface for different garbage allocation patterns.
 *
 * <p>Each implementation targets specific GC behaviors to highlight
 * differences between collectors (C4, G1, ZGC, Shenandoah).</p>
 *
 * <p>Implementations must be thread-safe as they are called from multiple
 * allocation threads concurrently.</p>
 */
public interface AllocationStrategy {

    /**
     * The allocation mode this strategy handles.
     */
    AllocationMode mode();

    /**
     * Initialize the strategy before allocation begins.
     * Called once per test run.
     *
     * @param liveSetSizeMB Target live set size in MB
     */
    default void initialize(int liveSetSizeMB) {}

    /**
     * Execute allocation for one iteration.
     *
     * @param bytesToAllocate Target bytes for this iteration
     * @return Result containing objects created and retained
     */
    AllocationResult allocate(long bytesToAllocate);

    /**
     * Called when stopping - cleanup any held references.
     * Should release all retained objects to allow GC.
     */
    default void cleanup() {}

    /**
     * Whether this strategy supports concurrent allocation from multiple threads.
     * If false, allocations will be serialized.
     */
    default boolean supportsConcurrent() {
        return true;
    }

    /**
     * Which GC collectors this pattern stresses most.
     * Used for documentation and test selection.
     */
    default String targetCollectorPattern() {
        return "All";
    }

    /**
     * Get current number of retained objects.
     */
    default int getRetainedCount() {
        return 0;
    }

    /**
     * Get current size of retained objects in bytes.
     */
    default long getRetainedSize() {
        return 0;
    }
}
