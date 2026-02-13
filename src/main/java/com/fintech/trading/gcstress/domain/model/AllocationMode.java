package com.fintech.trading.gcstress.domain.model;

/**
 * Sealed interface for allocation modes.
 * Enables exhaustive pattern matching in switch expressions.
 *
 * <p>Each mode targets specific GC behaviors to highlight differences
 * between collectors (C4, G1, ZGC, Shenandoah).</p>
 */
public sealed interface AllocationMode
    permits AllocationMode.SteadyLoad,
            AllocationMode.PromotionStorm,
            AllocationMode.Fragmentation,
            AllocationMode.CrossGenRefs,
            AllocationMode.HumongousObject,
            AllocationMode.MetaspacePressure,
            AllocationMode.DirectMemory,
            AllocationMode.SafepointStress,
            AllocationMode.GrowingHeap {

    /**
     * Human-readable name for the mode.
     */
    String name();

    /**
     * Target allocation rate in MB per second.
     */
    int allocationRateMBPerSec();

    /**
     * Target live set size in MB (objects retained in memory).
     */
    int liveSetSizeMB();

    /**
     * Description of what GC behavior this mode targets.
     */
    String description();

    /**
     * Steady allocation load - fills young generation, triggers minor GC.
     */
    record SteadyLoad(int allocationRateMBPerSec, int liveSetSizeMB) implements AllocationMode {
        public SteadyLoad() {
            this(200, 512);
        }

        @Override
        public String name() {
            return "STEADY_LOAD";
        }

        @Override
        public String description() {
            return "200 MB/sec allocation, 512 MB live set - fills young generation";
        }
    }

    /**
     * Promotion storm - 50% survival rate forces promotion to old generation.
     */
    record PromotionStorm(int allocationRateMBPerSec, int liveSetSizeMB) implements AllocationMode {
        public PromotionStorm() {
            this(150, 256);
        }

        @Override
        public String name() {
            return "PROMOTION_STORM";
        }

        @Override
        public String description() {
            return "150 MB/sec, 50% survival rate - floods old generation";
        }
    }

    /**
     * Fragmentation - small objects of varying sizes test allocator efficiency.
     */
    record Fragmentation(int allocationRateMBPerSec, int liveSetSizeMB) implements AllocationMode {
        public Fragmentation() {
            this(100, 128);
        }

        @Override
        public String name() {
            return "FRAGMENTATION";
        }

        @Override
        public String description() {
            return "100 MB/sec, small objects (100-1000 bytes) - tests allocator";
        }
    }

    /**
     * Cross-generational references - old objects holding young object references.
     * Specifically targets G1's remembered set overhead vs C4's barrier-based approach.
     */
    record CrossGenRefs(int allocationRateMBPerSec, int liveSetSizeMB) implements AllocationMode {
        public CrossGenRefs() {
            this(100, 256);
        }

        @Override
        public String name() {
            return "CROSS_GEN_REFS";
        }

        @Override
        public String description() {
            return "100 MB/sec, old->young refs - stresses G1 remembered sets";
        }
    }

    /**
     * Humongous objects - larger than half a G1 region (typically >= 1MB).
     * Forces humongous allocation path - highlights G1 vs C4 differences.
     * G1 allocates in dedicated regions; C4 handles large objects concurrently.
     */
    record HumongousObject(int allocationRateMBPerSec, int liveSetSizeMB) implements AllocationMode {
        public HumongousObject() {
            this(50, 128);
        }

        @Override
        public String name() {
            return "HUMONGOUS";
        }

        @Override
        public String description() {
            return "50 MB/sec, 1-4 MB objects - G1 humongous region allocation";
        }
    }

    /**
     * Metaspace pressure - dynamic class loading to stress class unloading paths.
     * ZGC and Shenandoah have concurrent class unloading; G1 requires safepoints.
     */
    record MetaspacePressure(int allocationRateMBPerSec, int liveSetSizeMB) implements AllocationMode {
        public MetaspacePressure() {
            this(10, 64);
        }

        @Override
        public String name() {
            return "METASPACE_PRESSURE";
        }

        @Override
        public String description() {
            return "10 MB/sec heap + dynamic class loading - stresses metaspace GC";
        }
    }

    /**
     * Direct memory - off-heap ByteBuffer allocation.
     * Triggers Cleaner references and affects GC differently per collector.
     */
    record DirectMemory(int allocationRateMBPerSec, int liveSetSizeMB) implements AllocationMode {
        public DirectMemory() {
            this(100, 128);
        }

        @Override
        public String name() {
            return "DIRECT_MEMORY";
        }

        @Override
        public String description() {
            return "100 MB/sec off-heap direct buffers - tests direct memory cleanup";
        }
    }

    /**
     * Safepoint stress - rapid thread state changes to trigger safepoints.
     * C4 has fewer global safepoints; G1 requires global safepoints for marking.
     */
    record SafepointStress(int allocationRateMBPerSec, int liveSetSizeMB) implements AllocationMode {
        public SafepointStress() {
            this(100, 64);
        }

        @Override
        public String name() {
            return "SAFEPOINT_STRESS";
        }

        @Override
        public String description() {
            return "100 MB/sec + thread state changes - measures time-to-safepoint";
        }
    }

    /**
     * Growing heap - live set grows from start to target over time.
     * Simulates memory leak or growing workload - tests mixed collection scaling.
     * G1 must transition from young-only to mixed collections; C4 handles continuously.
     */
    record GrowingHeap(
        int allocationRateMBPerSec,
        int startLiveSetMB,
        int targetLiveSetMB,
        int growthDurationSeconds
    ) implements AllocationMode {
        public GrowingHeap() {
            this(150, 100, 2048, 60);
        }

        @Override
        public String name() {
            return "GROWING_HEAP";
        }

        @Override
        public int liveSetSizeMB() {
            return startLiveSetMB;
        }

        @Override
        public String description() {
            return String.format("Grows live set %dMB -> %dMB over %ds - tests mixed collection scaling",
                startLiveSetMB, targetLiveSetMB, growthDurationSeconds);
        }
    }
}
