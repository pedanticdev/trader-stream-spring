package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Safepoint stress - rapid thread state changes to trigger safepoints.
 *
 * <p>Creates pressure on the safepoint mechanism through various techniques:</p>
 * <ul>
 *   <li>Thread.yield() - cooperative yielding</li>
 *   <li>Object.notifyAll() - monitor inflation</li>
 *   <li>System.currentTimeMillis() - can trigger safepoint check on some JVMs</li>
 *   <li>Integer.valueOf() - box cache access</li>
 *   <li>Class.forName() - class loading trigger</li>
 * </ul>
 *
 * <p>C4 has fewer global safepoints due to its concurrent nature, while G1
 * requires global safepoints for marking phases.</p>
 */
@Component
public class SafepointStressStrategy implements AllocationStrategy {

    private static final int MONITOR_COUNT = 1000;
    private static final int SMALL_OBJECT_SIZE = 100;

    private final AllocationMode mode = new AllocationMode.SafepointStress();
    private final Object[] monitors = new Object[MONITOR_COUNT];
    private final List<byte[]> liveSet = new ArrayList<>();
    private volatile boolean running = false;

    public SafepointStressStrategy() {
        for (int i = 0; i < monitors.length; i++) {
            monitors[i] = new Object();
        }
    }

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        liveSet.clear();
        running = true;

        // Create small live set
        int chunks = liveSetSizeMB;
        for (int i = 0; i < chunks; i++) {
            liveSet.add(new byte[1024 * 1024]);
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        int iterations = (int) (bytesToAllocate / 1000);
        int safepointTriggers = 0;
        long bytesAllocated = 0;

        for (int i = 0; i < iterations; i++) {
            int action = i % 6;
            switch (action) {
                case 0 -> {
                    // Thread.yield() triggers cooperative safepoint check
                    Thread.yield();
                    safepointTriggers++;
                }
                case 1 -> {
                    // Monitor operations can trigger safepoint
                    int idx = i % monitors.length;
                    synchronized (monitors[idx]) {
                        monitors[idx].notifyAll();
                    }
                    safepointTriggers++;
                }
                case 2 -> {
                    // Time access can trigger safepoint on some JVMs
                    System.currentTimeMillis();
                    safepointTriggers++;
                }
                case 3 -> {
                    // Box cache pollution
                    Integer.valueOf(i % 256);
                    bytesAllocated += 16; // Estimated box size
                }
                case 4 -> {
                    // Allocate small object
                    byte[] obj = new byte[SMALL_OBJECT_SIZE];
                    bytesAllocated += SMALL_OBJECT_SIZE;

                    // Occasionally retain
                    if (ThreadLocalRandom.current().nextDouble() < 0.01 && liveSet.size() < 10000) {
                        synchronized (liveSet) {
                            liveSet.add(obj);
                        }
                    }
                }
                case 5 -> {
                    // Thread-local access can trigger safepoint
                    Thread.currentThread().getId();
                    safepointTriggers++;
                }
            }
        }

        return new AllocationResult(iterations, bytesAllocated, liveSet.size());
    }

    @Override
    public void cleanup() {
        running = false;
        liveSet.clear();
    }

    @Override
    public String targetCollectorPattern() {
        return "Safepoint|Time-to-Safepoint";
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
