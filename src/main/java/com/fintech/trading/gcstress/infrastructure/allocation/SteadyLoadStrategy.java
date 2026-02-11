package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Steady allocation load - fills young generation, triggers minor GC.
 *
 * <p>Allocates transient objects that are immediately discardable,
 * causing frequent young generation collections.</p>
 */
@Component
public class SteadyLoadStrategy implements AllocationStrategy {

    private static final int OBJECT_SIZE = 100_000; // 100KB objects
    private final AllocationMode mode = new AllocationMode.SteadyLoad();
    private final List<byte[]> liveSet = new ArrayList<>();

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        liveSet.clear();
        // Create initial live set to maintain memory pressure
        int chunks = liveSetSizeMB;
        for (int i = 0; i < chunks; i++) {
            liveSet.add(new byte[1024 * 1024]); // 1MB chunks
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        int objects = (int) (bytesToAllocate / OBJECT_SIZE);
        long totalBytes = 0;

        for (int i = 0; i < objects; i++) {
            byte[] garbage = new byte[OBJECT_SIZE];
            totalBytes += garbage.length;
            // Immediately discard - these go to Eden and get collected
        }

        return new AllocationResult(objects, totalBytes, liveSet.size());
    }

    @Override
    public void cleanup() {
        liveSet.clear();
    }

    @Override
    public String targetCollectorPattern() {
        return "Young Generation";
    }

    @Override
    public int getRetainedCount() {
        return liveSet.size();
    }

    @Override
    public long getRetainedSize() {
        return (long) liveSet.size() * 1024 * 1024;
    }
}
