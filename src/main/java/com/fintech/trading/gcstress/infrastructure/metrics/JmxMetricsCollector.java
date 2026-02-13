package com.fintech.trading.gcstress.infrastructure.metrics;

import com.fintech.trading.gcstress.domain.model.GCMetrics;
import com.fintech.trading.gcstress.domain.model.GCMetrics.CollectorStats;
import com.fintech.trading.gcstress.domain.model.GCMetrics.SLACounts;
import com.fintech.trading.gcstress.domain.model.MemoryPoolMetrics;
import com.fintech.trading.gcstress.domain.port.MetricsCollector;
import com.sun.management.GarbageCollectionNotificationInfo;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.management.ListenerNotFoundException;
import javax.management.Notification;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.openmbean.CompositeData;
import java.lang.management.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * JMX-based metrics collector for GC and memory metrics.
 *
 * <p>Collects metrics from:</p>
 * <ul>
 *   <li>{@link GarbageCollectorMXBean} - GC counts and times</li>
 *   <li>{@link MemoryMXBean} - Heap usage</li>
 *   <li>{@link MemoryPoolMXBean} - Per-pool metrics</li>
 *   <li>Micrometer {@link Timer} - GC pause histogram</li>
 *   <li>GC Notifications - GC cause tracking</li>
 * </ul>
 */
public class JmxMetricsCollector implements MetricsCollector, NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(JmxMetricsCollector.class);

    private final MeterRegistry meterRegistry;
    private final PoolMemoryTracker poolTracker;
    private final MemoryMXBean memoryMXBean;
    private final ThreadMXBean threadMXBean;
    private final OperatingSystemMXBean osMXBean;
    private final List<GarbageCollectorMXBean> gcBeans;

    private final String cluster;
    private final String instance;

    // GC cause tracking
    private final Map<String, Long> gcCauseCounts = new ConcurrentHashMap<>();
    private final Map<String, String> lastGcCauses = new ConcurrentHashMap<>();
    private final Map<String, Long> lastPauseTimes = new ConcurrentHashMap<>();

    // Allocation rate tracking
    private long lastPoolUsed = 0;
    private Instant lastCaptureTime = Instant.now();
    private long allocationRateBytesPerSec = 0;

    public JmxMetricsCollector(MeterRegistry meterRegistry, String cluster) {
        this.meterRegistry = meterRegistry;
        this.poolTracker = new PoolMemoryTracker();
        this.memoryMXBean = ManagementFactory.getMemoryMXBean();
        this.threadMXBean = ManagementFactory.getThreadMXBean();
        this.osMXBean = ManagementFactory.getOperatingSystemMXBean();
        this.gcBeans = ManagementFactory.getGarbageCollectorMXBeans();

        this.cluster = cluster;
        this.instance = cluster + "-" + System.getProperty("server.port", "8080");

        // Register for GC notifications to track causes
        registerNotificationListeners();
    }

    private void registerNotificationListeners() {
        for (GarbageCollectorMXBean bean : gcBeans) {
            if (bean instanceof NotificationEmitter emitter) {
                try {
                    emitter.addNotificationListener(this, null, bean.getName());
                } catch (Exception e) {
                    log.debug("Failed to register GC notification listener: {}", e.getMessage());
                }
            }
        }
    }

    @Override
    public void handleNotification(Notification notification, Object handback) {
        if (notification.getType().equals(GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION)) {
            try {
                CompositeData cd = (CompositeData) notification.getUserData();
                GarbageCollectionNotificationInfo info = GarbageCollectionNotificationInfo.from(cd);

                String collector = handback.toString();
                String cause = info.getGcCause();
                long duration = info.getGcInfo().getDuration();

                // Track cause counts
                gcCauseCounts.merge(cause, 1L, Long::sum);

                // Track last cause per collector
                lastGcCauses.put(collector, cause);
                lastPauseTimes.put(collector, duration);

            } catch (Exception e) {
                log.trace("Failed to parse GC notification: {}", e.getMessage());
            }
        }
    }

    /**
     * Unregister notification listeners to prevent memory leaks.
     */
    public void shutdown() {
        for (GarbageCollectorMXBean bean : gcBeans) {
            if (bean instanceof NotificationEmitter emitter) {
                try {
                    emitter.removeNotificationListener(this);
                } catch (ListenerNotFoundException e) {
                    // Ignore
                }
            }
        }
    }

    @Override
    public GCMetrics captureGCMetrics() {
        Instant now = Instant.now();
        MemoryUsage heapUsage = memoryMXBean.getHeapMemoryUsage();

        long heapUsed = heapUsage.getUsed();
        long heapMax = heapUsage.getMax();
        double heapPercent = heapMax > 0 ? (heapUsed * 100.0 / heapMax) : 0;

        // Collect per-collector stats
        List<CollectorStats> collectors = new ArrayList<>();
        long totalCollections = 0;
        long totalPauseTime = 0;

        for (GarbageCollectorMXBean bean : gcBeans) {
            long count = bean.getCollectionCount();
            long time = bean.getCollectionTime();
            double avg = count > 0 ? (double) time / count : 0;

            String collectorName = bean.getName();
            String lastCause = lastGcCauses.getOrDefault(collectorName, "Unknown");
            long lastPause = lastPauseTimes.getOrDefault(collectorName, 0L);

            collectors.add(new CollectorStats(
                collectorName, count, time, avg, lastPause, lastCause
            ));

            totalCollections += count;
            totalPauseTime += time;
        }

        // Get percentiles from Micrometer
        GCPercentiles percentiles = calculateGCPercentiles();
        SLACounts slaCounts = calculateSLACounts(percentiles);

        // Calculate allocation rate
        updateAllocationRate(heapUsed, now);

        // Capture pool metrics
        MemoryPoolMetrics poolMetrics = poolTracker.captureMetrics();

        return new GCMetrics(
            now,
            cluster,
            instance,
            getCollectorType(),
            heapUsed,
            heapMax,
            heapPercent,
            poolMetrics,
            totalPauseTime,
            totalCollections,
            percentiles.p99(),
            percentiles.p999(),
            percentiles.max(),
            totalCollections > 0 ? (double) totalPauseTime / totalCollections : 0,
            allocationRateBytesPerSec,
            allocationRateBytesPerSec / (1024.0 * 1024.0),
            new HashMap<>(gcCauseCounts),
            slaCounts,
            collectors
        );
    }

    private void updateAllocationRate(long currentPoolUsed, Instant now) {
        long elapsedMs = Duration.between(lastCaptureTime, now).toMillis();
        if (elapsedMs > 0) {
            long delta = currentPoolUsed - lastPoolUsed;
            // Only count positive deltas (allocations, not GC collections)
            if (delta > 0) {
                allocationRateBytesPerSec = (delta * 1000) / elapsedMs;
            }
            lastPoolUsed = currentPoolUsed;
            lastCaptureTime = now;
        }
    }

    private GCPercentiles calculateGCPercentiles() {
        Timer gcTimer = meterRegistry.find("jvm.gc.pause").timer();
        if (gcTimer == null) {
            return new GCPercentiles(0, 0, 0);
        }

        double max = gcTimer.max(java.util.concurrent.TimeUnit.MILLISECONDS);
        double p99 = 0;
        double p999 = 0;

        try {
            p99 = gcTimer.percentile(0.99, java.util.concurrent.TimeUnit.MILLISECONDS);
            p999 = gcTimer.percentile(0.999, java.util.concurrent.TimeUnit.MILLISECONDS);

            if (Double.isNaN(p99) || p99 == 0) {
                p99 = max;
            }
            if (Double.isNaN(p999) || p999 == 0) {
                p999 = max;
            }
        } catch (Exception e) {
            p99 = max;
            p999 = max;
        }

        if (Double.isNaN(p99)) p99 = 0;
        if (Double.isNaN(p999)) p999 = 0;
        if (Double.isNaN(max)) max = 0;

        return new GCPercentiles(p99, p999, max);
    }

    private SLACounts calculateSLACounts(GCPercentiles percentiles) {
        Timer gcTimer = meterRegistry.find("jvm.gc.pause").timer();
        if (gcTimer == null || percentiles.max() == 0) {
            return SLACounts.EMPTY;
        }

        // Approximate SLA violations from histogram
        // In production, this would use actual histogram bucket counts
        long total = gcTimer.count();

        // Estimate based on max and p99
        long exceeds1ms = percentiles.max() > 1 ? total : 0;
        long exceeds10ms = percentiles.p99() > 10 ? (long) (total * 0.01) : 0;
        long exceeds50ms = percentiles.p99() > 50 ? (long) (total * 0.001) : 0;
        long exceeds100ms = percentiles.max() > 100 ? (long) (total * 0.0001) : 0;
        long exceeds500ms = percentiles.max() > 500 ? (long) (total * 0.00001) : 0;
        long exceeds1000ms = percentiles.max() > 1000 ? 1 : 0;

        return new SLACounts(
            exceeds1ms, exceeds10ms, exceeds50ms,
            exceeds100ms, exceeds500ms, exceeds1000ms
        );
    }

    @Override
    public MemoryPoolMetrics capturePoolMetrics() {
        return poolTracker.captureMetrics();
    }

    @Override
    public long getAllocationRateBytesPerSec() {
        return allocationRateBytesPerSec;
    }

    @Override
    public String getCollectorType() {
        for (GarbageCollectorMXBean bean : gcBeans) {
            String name = bean.getName().toLowerCase();
            if (name.contains("c4")) return "C4";
            if (name.contains("g1")) return "G1";
            if (name.contains("zgc")) return "ZGC";
            if (name.contains("shenandoah")) return "Shenandoah";
            if (name.contains("parallel")) return "Parallel";
            if (name.contains("cms")) return "CMS";
            if (name.contains("serial")) return "Serial";
        }
        return "Unknown";
    }

    @Override
    public String getCluster() {
        return cluster;
    }

    @Override
    public String getInstance() {
        return instance;
    }

    private record GCPercentiles(double p99, double p999, double max) {}
}
