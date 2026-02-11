package com.fintech.trading.gcstress.infrastructure.allocation;

import com.fintech.trading.gcstress.domain.model.AllocationMode;
import com.fintech.trading.gcstress.domain.model.AllocationResult;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Direct memory - off-heap ByteBuffer allocation.
 *
 * <p>Allocates memory outside the Java heap using ByteBuffer.allocateDirect().
 * This triggers Cleaner references and affects GC differently per collector:</p>
 * <ul>
 *   <li>Direct buffers are cleaned up by ReferenceHandler thread</li>
 *   <li>C4 handles reference processing concurrently</li>
 *   <li>G1 may have STW pauses during reference processing</li>
 * </ul>
 */
@Component
public class DirectMemoryStrategy implements AllocationStrategy {

    private static final Logger log = LoggerFactory.getLogger(DirectMemoryStrategy.class);
    private static final int BUFFER_SIZE_MIN = 64 * 1024; // 64KB
    private static final int BUFFER_SIZE_MAX = 512 * 1024; // 512KB
    private static final int MAX_RETAINED_BUFFERS = 500;

    private final AllocationMode mode = new AllocationMode.DirectMemory();
    private final List<ByteBuffer> retainedBuffers = new ArrayList<>();
    private volatile boolean oomReported = false;

    @Override
    public AllocationMode mode() {
        return mode;
    }

    @Override
    public void initialize(int liveSetSizeMB) {
        retainedBuffers.clear();
        oomReported = false;

        // Pre-allocate some direct buffers
        int bufferCount = Math.min(liveSetSizeMB * 2, MAX_RETAINED_BUFFERS / 2);
        for (int i = 0; i < bufferCount; i++) {
            try {
                int size = BUFFER_SIZE_MIN + ThreadLocalRandom.current().nextInt(BUFFER_SIZE_MAX - BUFFER_SIZE_MIN);
                ByteBuffer buffer = ByteBuffer.allocateDirect(size);
                // Write some data to actually use the memory
                buffer.put((byte) 1);
                buffer.flip();
                retainedBuffers.add(buffer);
            } catch (OutOfMemoryError e) {
                if (!oomReported) {
                    log.warn("Direct memory limit reached during initialization");
                    oomReported = true;
                }
                break;
            }
        }
    }

    @Override
    public AllocationResult allocate(long bytesToAllocate) {
        long allocated = 0;
        int count = 0;

        while (allocated < bytesToAllocate) {
            try {
                int size = BUFFER_SIZE_MIN +
                    ThreadLocalRandom.current().nextInt(BUFFER_SIZE_MAX - BUFFER_SIZE_MIN);

                ByteBuffer buffer = ByteBuffer.allocateDirect(size);
                // Touch the memory
                buffer.put((byte) ThreadLocalRandom.current().nextInt(256));
                buffer.flip();

                allocated += size;
                count++;

                // Retain some buffers (20% retention rate)
                if (ThreadLocalRandom.current().nextDouble() < 0.2) {
                    synchronized (retainedBuffers) {
                        if (retainedBuffers.size() < MAX_RETAINED_BUFFERS) {
                            retainedBuffers.add(buffer);
                        } else {
                            // Replace a random buffer to create churn
                            int idx = ThreadLocalRandom.current().nextInt(retainedBuffers.size());
                            ByteBuffer old = retainedBuffers.set(idx, buffer);
                            // Old buffer will be cleaned by GC when unreachable
                        }
                    }
                }
            } catch (OutOfMemoryError e) {
                // Direct buffer memory exhausted - clear some buffers and continue
                if (!oomReported) {
                    log.warn("Direct memory limit reached, clearing buffers");
                    oomReported = true;
                }
                synchronized (retainedBuffers) {
                    // Clear half the buffers
                    int toRemove = retainedBuffers.size() / 2;
                    for (int i = 0; i < toRemove && !retainedBuffers.isEmpty(); i++) {
                        retainedBuffers.remove(ThreadLocalRandom.current().nextInt(retainedBuffers.size()));
                    }
                }
                // Suggest GC to clean up direct buffer references
                System.gc();
                break;
            }
        }

        return new AllocationResult(count, allocated, retainedBuffers.size());
    }

    @Override
    public void cleanup() {
        retainedBuffers.clear();
        // Suggest GC to clean up direct buffer cleaners
        System.gc();
    }

    @Override
    public String targetCollectorPattern() {
        return "Direct Memory|Cleaner";
    }

    @Override
    public int getRetainedCount() {
        return retainedBuffers.size();
    }

    @Override
    public long getRetainedSize() {
        return (long) retainedBuffers.size() * ((BUFFER_SIZE_MIN + BUFFER_SIZE_MAX) / 2);
    }
}
