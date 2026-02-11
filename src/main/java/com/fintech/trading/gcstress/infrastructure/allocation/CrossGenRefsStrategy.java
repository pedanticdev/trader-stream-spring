package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Cross-generational references - old objects holding young object references.
 *
 * <p>Specifically targets G1's remembered set overhead vs C4's barrier-based approach.
 * G1 must scan card tables for old-to-young references; C4 uses load barriers
 * that avoid this overhead.</p>
 */
@Component
public class CrossGenRefsStrategy implements AllocationStrategy {

    private static final int OBJECT_SIZE = 10_000; // 10KB objects
    private static final int MAX_CROSS_GEN_REFS = 2000;
    private static final int OLD_REF_COUNT = 1000;
    private final AllocationMode mode = new AllocationMode.CrossGenRefs();
    private final List<byte[]> liveSet = new ArrayList<>();
    // Cross-generational references - old objects holding young object refs
    private final ConcurrentHashMap<String, Object> crossGenRefs = new ConcurrentHashMap<>();

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        liveSet.clear();
        crossGenRefs.clear();

        // Create initial live set (old generation)
        int chunks = liveSetSizeMB;
        for (int i = 0; i < chunks; i++) {
            liveSet.add(new byte[1024 * 1024]);
        }

        // Initialize old references
        for (int i = 0; i < OLD_REF_COUNT; i++) {
            crossGenRefs.put("old-ref-" + i, new Object());
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        int objects = (int) (bytesToAllocate / OBJECT_SIZE);
        long totalBytes = 0;

        for (int i = 0; i < objects; i++) {
            // Create young object
            byte[] young = new byte[OBJECT_SIZE];
            totalBytes += OBJECT_SIZE;

            // Store reference in old object (cross-gen ref)
            // This forces G1 to update remembered sets
            String key = "young-" + ThreadLocalRandom.current().nextInt(MAX_CROSS_GEN_REFS);
            crossGenRefs.put(key, young);

            // Remove old reference to create churn
            if (crossGenRefs.size() > MAX_CROSS_GEN_REFS) {
                // Remove a random entry to maintain size
                String removeKey = "young-" + ThreadLocalRandom.current().nextInt(MAX_CROSS_GEN_REFS);
                crossGenRefs.remove(removeKey);
            }
        }

        return new AllocationResult(objects, totalBytes, liveSet.size() + crossGenRefs.size());
    }

    @Override
    public void cleanup() {
        liveSet.clear();
        crossGenRefs.clear();
    }

    @Override
    public String targetCollectorPattern() {
        return "Remembered Set|Card Table";
    }

    @Override
    public int getRetainedCount() {
        return liveSet.size() + crossGenRefs.size();
    }

    @Override
    public long getRetainedSize() {
        return (long) liveSet.size() * 1024 * 1024 + (long) crossGenRefs.size() * OBJECT_SIZE;
    }
}
