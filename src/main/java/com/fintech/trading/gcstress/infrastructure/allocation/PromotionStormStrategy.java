package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Promotion storm - 50% survival rate forces promotion to old generation.
 *
 * <p>Creates objects with a configurable survival rate, forcing premature
 * promotion to the old generation. This tests mixed GC behavior in G1
 * and concurrent relocation in C4.</p>
 */
@Component
public class PromotionStormStrategy implements AllocationStrategy {

    private static final int OBJECT_SIZE = 100_000; // 100KB objects
    private static final int MAX_LIVE_SET_SIZE = 1000;
    private final AllocationMode mode = new AllocationMode.PromotionStorm();
    private final List<byte[]> liveSet = new ArrayList<>();
    private final List<byte[]> survivors = new ArrayList<>();

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        liveSet.clear();
        survivors.clear();
        // Create smaller initial live set for promotion testing
        int chunks = liveSetSizeMB / 2;
        for (int i = 0; i < chunks; i++) {
            liveSet.add(new byte[1024 * 1024]);
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        int objects = (int) (bytesToAllocate / OBJECT_SIZE);
        long totalBytes = 0;
        int retained = 0;

        survivors.clear();

        for (int i = 0; i < objects; i++) {
            byte[] obj = new byte[OBJECT_SIZE];
            totalBytes += OBJECT_SIZE;

            // 50% survival rate
            if (i % 2 == 0) {
                survivors.add(obj);
                retained++;
            }
        }

        // Occasionally promote survivors to live set (5% chance)
        if (ThreadLocalRandom.current().nextInt(100) < 5) {
            synchronized (liveSet) {
                for (byte[] survivor : survivors) {
                    if (liveSet.size() < MAX_LIVE_SET_SIZE) {
                        liveSet.add(survivor);
                    }
                }
            }
        }

        return new AllocationResult(objects, totalBytes, liveSet.size());
    }

    @Override
    public void cleanup() {
        liveSet.clear();
        survivors.clear();
    }

    @Override
    public String targetCollectorPattern() {
        return "Old Generation|Mixed GC";
    }

    @Override
    public int getRetainedCount() {
        return liveSet.size();
    }

    @Override
    public long getRetainedSize() {
        return (long) liveSet.size() * OBJECT_SIZE;
    }
}
