package com.fintech.trading.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Service for generating meaningful GC pressure to stress test collectors.
 *
 * <p>Inspired by the Jakarta EE version, this creates realistic garbage patterns
 * that trigger actual GC cycles rather than being optimized away by escape analysis.</p>
 *
 * <p>Key techniques:</p>
 * <ul>
 *   <li>Live set maintenance - keeps objects alive to create memory pressure</li>
 *   <li>Promotable objects - objects that survive young GC to test old collection</li>
 *   <li>Cross-generational refs - old→young references (G1 remembered set overhead)</li>
 *   <li>Fragmentation - small objects of varying sizes</li>
 * </ul>
 */
@Service
public class MemoryPressureService {

    private static final Logger log = LoggerFactory.getLogger(MemoryPressureService.class);
    private static final int MB = 1024 * 1024;
    private static final int ONE_MB_CHUNK = new byte[MB].length;

    private ExecutorService executor;

    // Live set - objects kept alive to maintain memory pressure
    private final List<byte[]> liveSet = new ArrayList<>();
    // Cross-generational references - old objects holding young object refs
    private final ConcurrentHashMap<String, Object> crossGenRefs = new ConcurrentHashMap<>();

    private volatile boolean running = false;
    private volatile String currentMode = "NONE";

    /**
     * Start generating memory pressure with the specified mode.
     */
    public void startPressure(AllocationMode mode) {
        if (running) {
            log.warn("Memory pressure already running in mode: {}", currentMode);
            return;
        }

        // Create new executor if needed
        if (executor == null || executor.isShutdown()) {
            executor = Executors.newFixedThreadPool(4);
        }

        running = true;
        currentMode = mode.name();
        log.info("Starting memory pressure: {} ({} MB/sec, {} MB live set)",
                mode.name(), mode.allocationRateMBPerSec, mode.liveSetSizeMB);

        // Initialize live set
        initializeLiveSet(mode.liveSetSizeMB);

        // Start allocation threads
        for (int i = 0; i < 4; i++) {
            final int threadId = i;
            executor.submit(() -> allocationLoop(threadId, mode));
        }
    }

    /**
     * Stop generating memory pressure.
     */
    public void stopPressure() {
        if (!running) {
            return;
        }

        running = false;
        executor.shutdownNow();
        liveSet.clear();
        crossGenRefs.clear();

        log.info("Memory pressure stopped. Mode was: {}", currentMode);
        currentMode = "NONE";
    }

    /**
     * Initialize the live set with large objects that will be kept alive.
     */
    private void initializeLiveSet(int targetSizeMB) {
        liveSet.clear();

        // Create 1MB chunks to fill the live set
        int chunks = targetSizeMB;
        for (int i = 0; i < chunks; i++) {
            liveSet.add(new byte[MB]);
        }

        // Initialize cross-generational references (old → young)
        for (int i = 0; i < 1000; i++) {
            crossGenRefs.put("old-ref-" + i, new Object());
        }

        log.info("Initialized live set: {} MB, {} cross-gen refs",
                liveSet.size() * MB / MB, crossGenRefs.size());
    }

    /**
     * Main allocation loop that runs in each thread.
     */
    private void allocationLoop(int threadId, AllocationMode mode) {
        long bytesPerIteration = (mode.allocationRateMBPerSec * MB) / 4 / 10; // 4 threads, 10 iterations/sec
        long sleepTimeMs = 100;

        log.debug("Thread {} started: {} bytes/iteration", threadId, bytesPerIteration);

        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                long start = System.nanoTime();

                switch (mode) {
                    case STEADY_LOAD -> allocateSteadyLoad(bytesPerIteration);
                    case PROMOTION_STORM -> allocatePromotable(bytesPerIteration);
                    case FRAGMENTATION -> allocateFragmentation(bytesPerIteration);
                    case CROSS_GEN_REFS -> allocateCrossGenRefs(bytesPerIteration);
                }

                // Maintain timing
                long elapsed = (System.nanoTime() - start) / 1_000_000;
                if (elapsed < sleepTimeMs) {
                    Thread.sleep(sleepTimeMs - elapsed);
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Allocation error in thread {}", threadId, e);
            }
        }
    }

    /**
     * Steady load - allocate transient objects that are immediately GC'd.
     */
    private void allocateSteadyLoad(long bytesPerIteration) {
        int objects = (int) (bytesPerIteration / 100_000); // 100KB objects
        for (int i = 0; i < objects; i++) {
            byte[] garbage = new byte[100_000];
            // Immediately discard - these go to Eden
        }
    }

    /**
     * Promotion storm - 50% survival rate to flood old generation.
     */
    private void allocatePromotable(long bytesPerIteration) {
        int objects = (int) (bytesPerIteration / 100_000);
        List<byte[]> survivors = new ArrayList<>(objects / 2);

        for (int i = 0; i < objects; i++) {
            byte[] obj = new byte[100_000];
            if (i % 2 == 0) {
                survivors.add(obj); // 50% survive
            }
        }

        // Occasionally promote survivors to live set
        if (ThreadLocalRandom.current().nextInt(100) < 5) {
            synchronized (liveSet) {
                for (byte[] survivor : survivors) {
                    if (liveSet.size() < 1000) { // Cap live set size
                        liveSet.add(survivor);
                    }
                }
            }
        }
    }

    /**
     * Fragmentation - allocate small objects of varying sizes.
     */
    private void allocateFragmentation(long bytesPerIteration) {
        long allocated = 0;
        while (allocated < bytesPerIteration) {
            int size = 100 + ThreadLocalRandom.current().nextInt(900);
            byte[] fragment = new byte[size];
            allocated += size;
        }
    }

    /**
     * Cross-generational references - old objects holding young object refs.
     * This specifically targets G1's remembered set overhead.
     */
    private void allocateCrossGenRefs(long bytesPerIteration) {
        int objects = (int) (bytesPerIteration / 10_000); // 10KB objects

        for (int i = 0; i < objects; i++) {
            // Create young object
            byte[] young = new byte[10_000];

            // Store reference in old object (cross-gen ref)
            String key = "young-" + ThreadLocalRandom.current().nextInt(1000);
            crossGenRefs.put(key, young);

            // Remove old reference to create churn
            if (crossGenRefs.size() > 2000) {
                crossGenRefs.keys().nextElement();
            }
        }
    }

    /**
     * Get current status.
     */
    public Status getStatus() {
        return new Status(
                running,
                currentMode,
                liveSet.size() * MB / MB,
                crossGenRefs.size()
        );
    }

    /**
     * Status record.
     */
    public record Status(
            boolean running,
            String mode,
            long liveSetSizeMB,
            int crossGenRefCount
    ) {}

    /**
     * Allocation modes with specific parameters.
     */
    public enum AllocationMode {
        /** 200 MB/sec allocation, 512 MB live set */
        STEADY_LOAD(200, 512),

        /** 50% survival rate to test old generation collection */
        PROMOTION_STORM(150, 256),

        /** Small objects (100-1000 bytes) to test fragmentation */
        FRAGMENTATION(100, 128),

        /** Old→young references to test G1 remembered set vs C4 */
        CROSS_GEN_REFS(100, 256);

        final int allocationRateMBPerSec;
        final int liveSetSizeMB;

        AllocationMode(int allocationRateMBPerSec, int liveSetSizeMB) {
            this.allocationRateMBPerSec = allocationRateMBPerSec;
            this.liveSetSizeMB = liveSetSizeMB;
        }
    }
}
