package com.fintech.trading.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Service for generating garbage to stress test GC behavior.
 *
 * <p>Allocates large amounts of short-lived objects to trigger
 * minor GC cycles and eventually major GC cycles.</p>
 */
@Service
public class GarbageGenerator {

    private static final Logger log = LoggerFactory.getLogger(GarbageGenerator.class);
    private static final int BYTES_PER_MB = 1024 * 1024;

    private final ExecutorService executor = Executors.newFixedThreadPool(4);

    /**
     * Generate garbage in the background to stress GC.
     *
     * @param mbPerSecond MegaBytes to allocate per second
     * @param durationSeconds How long to run the garbage generator
     */
    public void generateGarbage(int mbPerSecond, int durationSeconds) {
        executor.submit(() -> {
            long endTime = System.currentTimeMillis() + (durationSeconds * 1000L);
            long allocated = 0;

            while (System.currentTimeMillis() < endTime) {
                try {
                    // Allocate 1MB chunks
                    List<byte[]> garbage = new ArrayList<>(mbPerSecond);
                    for (int i = 0; i < mbPerSecond; i++) {
                        garbage.add(new byte[BYTES_PER_MB]);
                        allocated += BYTES_PER_MB;
                    }

                    // Immediately discard to create short-lived garbage
                    // This fills the young generation and triggers minor GCs
                    garbage.clear();

                    // Small sleep to control allocation rate
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            log.info("Garbage generation complete. Allocated {} MB total", allocated / BYTES_PER_MB);
        });
    }

    /**
     * Generate garbage continuously until stopped.
     *
     * @param mbPerSecond MegaBytes to allocate per second
     */
    public void generateContinuousGarbage(int mbPerSecond) {
        generateGarbage(mbPerSecond, Integer.MAX_VALUE);
    }

    /**
     * Stop garbage generation.
     */
    public void stop() {
        executor.shutdownNow();
    }
}
