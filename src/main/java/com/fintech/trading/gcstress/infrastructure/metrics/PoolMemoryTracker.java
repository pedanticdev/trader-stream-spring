package com.fintech.trading.gcstress.infrastructure.metrics;

import com.fintech.trading.gcstress.domain.model.MemoryPoolMetrics;
import com.fintech.trading.gcstress.domain.model.MemoryPoolMetrics.PoolMetrics;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.util.List;

/**
 * Tracks per-pool memory metrics for detailed GC analysis.
 *
 * <p>Captures memory usage across different heap generations (Eden, Survivor, Old)
 * and non-heap pools (Metaspace, CodeCache, Direct Memory).</p>
 */
public class PoolMemoryTracker {

    private final List<MemoryPoolMXBean> memoryPools;
    private final List<BufferPoolMXBean> bufferPools;

    public PoolMemoryTracker() {
        this.memoryPools = ManagementFactory.getMemoryPoolMXBeans();
        this.bufferPools = ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class);
    }

    /**
     * Capture current memory pool metrics.
     *
     * @return Metrics for all memory pools
     */
    public MemoryPoolMetrics captureMetrics() {
        PoolMetrics eden = PoolMetrics.EMPTY;
        PoolMetrics survivor = PoolMetrics.EMPTY;
        PoolMetrics old = PoolMetrics.EMPTY;
        PoolMetrics humongous = PoolMetrics.EMPTY;
        PoolMetrics metaspace = PoolMetrics.EMPTY;
        PoolMetrics codeCache = PoolMetrics.EMPTY;
        PoolMetrics directMemory = PoolMetrics.EMPTY;

        for (MemoryPoolMXBean pool : memoryPools) {
            String name = pool.getName().toLowerCase();
            PoolMetrics metrics = toPoolMetrics(pool);

            if (name.contains("eden") || name.contains("ps survivor") && name.contains("space")) {
                // Handle "PS Eden Space", "G1 Eden Space", etc.
                if (name.contains("eden")) {
                    eden = metrics;
                }
            } else if (name.contains("survivor")) {
                survivor = metrics;
            } else if (name.contains("old") || name.contains("tenured") ||
                       name.contains("g1 mixed") || name.contains("ps old")) {
                old = metrics;
            } else if (name.contains("humongous")) {
                humongous = metrics;
            } else if (name.contains("metaspace")) {
                metaspace = metrics;
            } else if (name.contains("code")) {
                codeCache = metrics;
            }
        }

        // Handle G1-specific pool names
        for (MemoryPoolMXBean pool : memoryPools) {
            String name = pool.getName();
            PoolMetrics metrics = toPoolMetrics(pool);

            if (name.equals("G1 Eden Space")) {
                eden = metrics;
            } else if (name.equals("G1 Survivor Space")) {
                survivor = metrics;
            } else if (name.equals("G1 Old Gen")) {
                old = metrics;
            } else if (name.equals("G1 Humongous Space")) {
                humongous = metrics;
            }
        }

        // Track direct buffer pool
        for (BufferPoolMXBean bufferPool : bufferPools) {
            if (bufferPool.getName().equals("direct")) {
                directMemory = new PoolMetrics(
                    "Direct Memory",
                    "Non-Heap",
                    bufferPool.getMemoryUsed(),
                    bufferPool.getTotalCapacity(),
                    -1, // No max for direct memory
                    0
                );
            }
        }

        return new MemoryPoolMetrics(
            eden, survivor, old, humongous, metaspace, codeCache, directMemory
        );
    }

    private PoolMetrics toPoolMetrics(MemoryPoolMXBean pool) {
        var usage = pool.getUsage();
        if (usage == null) {
            return PoolMetrics.EMPTY;
        }

        long used = usage.getUsed();
        long committed = usage.getCommitted();
        long max = usage.getMax();
        double percent = max > 0 ? (used * 100.0 / max) : 0;

        String type = pool.getType() == MemoryType.HEAP ? "Heap" : "Non-Heap";

        return new PoolMetrics(pool.getName(), type, used, committed, max, percent);
    }

    /**
     * Get the total heap used across all heap pools.
     *
     * @return Total heap used in bytes
     */
    public long getTotalHeapUsed() {
        return memoryPools.stream()
            .filter(pool -> pool.getType() == MemoryType.HEAP)
            .mapToLong(pool -> pool.getUsage() != null ? pool.getUsage().getUsed() : 0)
            .sum();
    }

    /**
     * Get the total heap max across all heap pools.
     *
     * @return Total heap max in bytes
     */
    public long getTotalHeapMax() {
        return memoryPools.stream()
            .filter(pool -> pool.getType() == MemoryType.HEAP)
            .mapToLong(pool -> pool.getUsage() != null ? pool.getUsage().getMax() : 0)
            .sum();
    }

    /**
     * Get direct memory usage.
     *
     * @return Direct memory used in bytes
     */
    public long getDirectMemoryUsed() {
        return bufferPools.stream()
            .filter(bp -> bp.getName().equals("direct"))
            .mapToLong(BufferPoolMXBean::getMemoryUsed)
            .sum();
    }
}
