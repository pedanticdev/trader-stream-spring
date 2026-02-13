package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Growing heap allocation - live set grows from start to target over time.
 *
 * <p>Simulates memory leak or growing workload - tests mixed collection scaling.
 * G1 must transition from young-only to mixed collections; C4 handles continuously.</p>
 *
 * <p>The live set grows linearly from startLiveSetMB to targetLiveSetMB over
 * growthDurationSeconds, while transient garbage is allocated at the specified rate.</p>
 */
@Component
public class GrowingHeapStrategy implements AllocationStrategy {

    private static final int OBJECT_SIZE = 100_000; // 100KB objects
    private final AllocationMode.GrowingHeap mode = new AllocationMode.GrowingHeap();
    private final List<byte[]> liveSet = new ArrayList<>();
    private volatile long startTime;

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        liveSet.clear();
        startTime = System.currentTimeMillis();

        // Create initial live set at start size
        for (int i = 0; i < mode.startLiveSetMB(); i++) {
            liveSet.add(new byte[1024 * 1024]);
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        // Calculate elapsed time and growth progress
        long elapsed = (System.currentTimeMillis() - startTime) / 1000;
        double progress = Math.min(1.0, (double) elapsed / mode.growthDurationSeconds());

        // Calculate current target live set based on linear interpolation
        int targetLiveSetMB = (int) (mode.startLiveSetMB() +
            progress * (mode.targetLiveSetMB() - mode.startLiveSetMB()));

        // Grow live set to target
        while (liveSet.size() < targetLiveSetMB) {
            liveSet.add(new byte[1024 * 1024]);
        }

        // Allocate transient garbage at specified rate
        int objects = (int) (bytesToAllocate / OBJECT_SIZE);
        long totalBytes = 0;

        for (int i = 0; i < objects; i++) {
            byte[] garbage = new byte[OBJECT_SIZE];
            totalBytes += garbage.length;
        }

        return new AllocationResult(objects, totalBytes, liveSet.size());
    }

    @Override
    public void cleanup() {
        liveSet.clear();
    }

    @Override
    public String targetCollectorPattern() {
        return "Mixed Collections";
    }

    @Override
    public int getRetainedCount() {
        return liveSet.size();
    }

    @Override
    public long getRetainedSize() {
        return (long) liveSet.size() * 1024 * 1024;
    }

    /**
     * Get current progress as a percentage (0-100).
     */
    public int getProgressPercent() {
        long elapsed = (System.currentTimeMillis() - startTime) / 1000;
        return (int) Math.min(100, (elapsed * 100) / mode.growthDurationSeconds());
    }

    /**
     * Get current live set size in MB.
     */
    public int getCurrentLiveSetMB() {
        return liveSet.size();
    }
}
