package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Fragmentation - small objects of varying sizes test allocator efficiency.
 *
 * <p>Allocates objects ranging from 100 to 1000 bytes, creating memory
 * fragmentation that challenges allocator efficiency. Some collectors
 * handle fragmentation better than others.</p>
 */
@Component
public class FragmentationStrategy implements AllocationStrategy {

    private static final int MIN_SIZE = 100;
    private static final int MAX_SIZE = 1000;
    private final AllocationMode mode = new AllocationMode.Fragmentation();
    private final List<byte[]> liveSet = new ArrayList<>();
    private int totalRetainedBytes = 0;

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        liveSet.clear();
        totalRetainedBytes = 0;

        // Create fragmented live set with small objects
        int targetBytes = liveSetSizeMB * 1024 * 1024;
        while (totalRetainedBytes < targetBytes) {
            int size = MIN_SIZE + ThreadLocalRandom.current().nextInt(MAX_SIZE - MIN_SIZE);
            liveSet.add(new byte[size]);
            totalRetainedBytes += size;
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        long allocated = 0;
        int count = 0;

        while (allocated < bytesToAllocate) {
            int size = MIN_SIZE + ThreadLocalRandom.current().nextInt(MAX_SIZE - MIN_SIZE);
            byte[] fragment = new byte[size];
            allocated += size;
            count++;

            // Occasionally retain to maintain fragmentation
            if (ThreadLocalRandom.current().nextDouble() < 0.01 && liveSet.size() < 50000) {
                liveSet.add(fragment);
                totalRetainedBytes += size;
            }
        }

        return new AllocationResult(count, allocated, liveSet.size());
    }

    @Override
    public void cleanup() {
        liveSet.clear();
        totalRetainedBytes = 0;
    }

    @Override
    public String targetCollectorPattern() {
        return "Allocator|Compaction";
    }

    @Override
    public int getRetainedCount() {
        return liveSet.size();
    }

    @Override
    public long getRetainedSize() {
        return totalRetainedBytes;
    }
}
