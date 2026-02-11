package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Humongous objects - larger than half a G1 region (typically >= 1MB).
 *
 * <p>Forces humongous allocation path - highlights G1 vs C4 differences:</p>
 * <ul>
 *   <li>G1 allocates humongous objects in dedicated regions, causing STW pauses</li>
 *   <li>C4 handles large objects concurrently without special region handling</li>
 * </ul>
 *
 * <p>G1 default region size is 2MB, so objects >= 1MB are humongous.</p>
 */
@Component
public class HumongousObjectStrategy implements AllocationStrategy {

    // G1 default region size is 2MB, humongous >= 1MB
    private static final int HUMONGOUS_SIZE_MIN = 1024 * 1024; // 1MB
    private static final int HUMONGOUS_SIZE_MAX = 4 * 1024 * 1024; // 4MB
    private static final int MAX_RETAINED_HUMONGOUS = 64;

    private final AllocationMode mode = new AllocationMode.HumongousObject();
    private final List<byte[]> retainedHumongous = new ArrayList<>();

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        retainedHumongous.clear();

        // Pre-allocate some humongous objects to fill humongous regions
        int initialCount = Math.min(liveSetSizeMB / 4, MAX_RETAINED_HUMONGOUS / 2);
        for (int i = 0; i < initialCount; i++) {
            int size = HUMONGOUS_SIZE_MIN + ThreadLocalRandom.current().nextInt(HUMONGOUS_SIZE_MAX - HUMONGOUS_SIZE_MIN);
            retainedHumongous.add(new byte[size]);
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        long allocated = 0;
        int count = 0;

        while (allocated < bytesToAllocate) {
            int size = HUMONGOUS_SIZE_MIN +
                ThreadLocalRandom.current().nextInt(HUMONGOUS_SIZE_MAX - HUMONGOUS_SIZE_MIN);

            byte[] humongous = new byte[size];
            allocated += size;
            count++;

            // Retain some to create humongous region pressure (10% retention)
            if (ThreadLocalRandom.current().nextDouble() < 0.1) {
                synchronized (retainedHumongous) {
                    if (retainedHumongous.size() < MAX_RETAINED_HUMONGOUS) {
                        retainedHumongous.add(humongous);
                    } else {
                        // Replace a random existing one to create churn
                        int idx = ThreadLocalRandom.current().nextInt(retainedHumongous.size());
                        retainedHumongous.set(idx, humongous);
                    }
                }
            }
        }

        return new AllocationResult(count, allocated, retainedHumongous.size());
    }

    @Override
    public void cleanup() {
        retainedHumongous.clear();
    }

    @Override
    public String targetCollectorPattern() {
        return "G1 Humongous|C4 Large";
    }

    @Override
    public int getRetainedCount() {
        return retainedHumongous.size();
    }

    @Override
    public long getRetainedSize() {
        return retainedHumongous.stream()
            .mapToLong(arr -> arr.length)
            .sum();
    }
}
