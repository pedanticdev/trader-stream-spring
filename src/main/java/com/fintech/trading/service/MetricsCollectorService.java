package com.fintech.trading.service;

import com.fintech.trading.dto.GCMetricsSnapshot;
import com.fintech.trading.dto.JVMMetricsSnapshot;
import com.fintech.trading.gcstress.infrastructure.metrics.PoolMemoryTracker;
import com.fintech.trading.websocket.StressTestWebSocketHandler;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import javax.management.NotificationEmitter;
import java.lang.management.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for collecting and broadcasting JVM and GC metrics.
 *
 * <p>Uses JMX beans and Micrometer to capture metrics at regular intervals,
 * then broadcasts them via WebSocket to connected clients.</p>
 */
@Service
public class MetricsCollectorService {

    private static final Logger log = LoggerFactory.getLogger(MetricsCollectorService.class);

    private final MeterRegistry meterRegistry;
    private final StressTestWebSocketHandler websocketHandler;
    private final MemoryMXBean memoryMXBean;
    private final ThreadMXBean threadMXBean;
    private final OperatingSystemMXBean osMXBean;
    private final List<GarbageCollectorMXBean> gcBeans;
    private final PoolMemoryTracker poolTracker;
    private final String cluster;

    // GC cause tracking
    private final Map<String, Long> gcCauseCounts = new ConcurrentHashMap<>();
    private final Map<String, String> lastGcCauses = new ConcurrentHashMap<>();
    private final Map<String, Long> lastPauseTimes = new ConcurrentHashMap<>();

    // Allocation rate tracking
    private long lastPoolUsed = 0;
    private Instant lastCaptureTime = Instant.now();
    private long allocationRateBytesPerSec = 0;

    public MetricsCollectorService(MeterRegistry meterRegistry,
                                   StressTestWebSocketHandler websocketHandler) {
        this.meterRegistry = meterRegistry;
        this.websocketHandler = websocketHandler;
        this.memoryMXBean = ManagementFactory.getMemoryMXBean();
        this.threadMXBean = ManagementFactory.getThreadMXBean();
        this.osMXBean = ManagementFactory.getOperatingSystemMXBean();
        this.gcBeans = ManagementFactory.getGarbageCollectorMXBeans();
        this.poolTracker = new PoolMemoryTracker();

        // Determine cluster from system property or default to local
        this.cluster = System.getProperty("cluster.type", "local");

        // Register for GC notifications to track causes
        registerNotificationListeners();
    }

    private void registerNotificationListeners() {
        for (GarbageCollectorMXBean bean : gcBeans) {
            if (bean instanceof NotificationEmitter emitter) {
                try {
                    emitter.addNotificationListener(this::handleGCNotification, null, bean.getName());
                } catch (Exception e) {
                    log.debug("Failed to register GC notification listener: {}", e.getMessage());
                }
            }
        }
    }

    private void handleGCNotification(javax.management.Notification notification, Object handback) {
        if (notification.getType().equals("com.sun.management.gc.notification")) {
            try {
                var userData = notification.getUserData();
                if (userData instanceof java.util.Map<?, ?> data) {
                    String cause = (String) data.get("gcCause");
                    Long duration = (Long) data.get("gcDuration");

                    if (cause != null) {
                        gcCauseCounts.merge(cause, 1L, Long::sum);
                        lastGcCauses.put(handback.toString(), cause);
                        if (duration != null) {
                            lastPauseTimes.put(handback.toString(), duration);
                        }
                    }
                }
            } catch (Exception e) {
                log.trace("Failed to parse GC notification: {}", e.getMessage());
            }
        }
    }

    /**
     * Start streaming GC metrics every second.
     *
     * @return Flux that emits GC metrics snapshots
     */
    public Flux<GCMetricsSnapshot> streamGCMetrics() {
        return Flux.interval(Duration.ofSeconds(1))
                .publishOn(Schedulers.boundedElastic())
                .map(tick -> captureGCMetrics())
                .doOnNext(snapshot -> {
                    if (websocketHandler.getSessionCount() > 0) {
                        websocketHandler.broadcast("GC_METRICS", snapshot);
                    }
                })
                .doOnSubscribe(sub -> log.info("Started GC metrics streaming for cluster: {}", cluster));
    }

    /**
     * Start streaming JVM metrics every second.
     *
     * @return Flux that emits JVM metrics snapshots
     */
    public Flux<JVMMetricsSnapshot> streamJVMMetrics() {
        return Flux.interval(Duration.ofSeconds(1))
                .publishOn(Schedulers.boundedElastic())
                .map(tick -> captureJVMMetrics())
                .doOnNext(snapshot -> {
                    if (websocketHandler.getSessionCount() > 0) {
                        websocketHandler.broadcast("JVM_METRICS", snapshot);
                    }
                })
                .doOnSubscribe(sub -> log.info("Started JVM metrics streaming for cluster: {}", cluster));
    }

    /**
     * Capture current GC metrics from JMX and Micrometer.
     */
    private GCMetricsSnapshot captureGCMetrics() {
        Instant now = Instant.now();
        MemoryUsage heapUsage = memoryMXBean.getHeapMemoryUsage();
        long heapUsed = heapUsage.getUsed();
        long heapMax = heapUsage.getMax();
        double heapPercent = (heapMax > 0) ? (heapUsed * 100.0) / heapMax : 0;

        // Collect per-GC stats from JMX
        var collectors = gcBeans.stream()
                .map(bean -> {
                    long count = bean.getCollectionCount();
                    long time = bean.getCollectionTime();
                    String collectorName = bean.getName();
                    String lastCause = lastGcCauses.getOrDefault(collectorName, "Unknown");
                    long lastPause = lastPauseTimes.getOrDefault(collectorName, 0L);

                    return GCMetricsSnapshot.GCCollectorStats.builder()
                            .name(collectorName)
                            .collectionCount(count)
                            .collectionTimeMs(time)
                            .avgPauseMs(count > 0 ? (double) time / count : 0)
                            .lastPauseMs(lastPause)
                            .lastGcCause(lastCause)
                            .build();
                })
                .toList();

        long totalCollections = collectors.stream()
                .mapToLong(GCMetricsSnapshot.GCCollectorStats::getCollectionCount)
                .sum();

        long totalPauseTime = collectors.stream()
                .mapToLong(GCMetricsSnapshot.GCCollectorStats::getCollectionTimeMs)
                .sum();

        // Get percentiles from Micrometer's jvm.gc.pause timer
        GCPercentiles percentiles = calculateGCPercentiles();
        GCMetricsSnapshot.SLAViolations slaViolations = calculateSLAViolations(percentiles);
        GCMetricsSnapshot.ExactSLACounts exactSLACounts = calculateExactSLACounts(percentiles);

        // Update allocation rate
        updateAllocationRate(heapUsed, now);

        // Capture memory pool stats
        List<GCMetricsSnapshot.MemoryPoolStats> poolStats = capturePoolStats();

        return GCMetricsSnapshot.builder()
                .cluster(cluster)
                .instance(getInstanceName())
                .jvmType(System.getProperty("java.vm.name"))
                .collectorType(getCollectorType())
                .p99PauseMs(percentiles.p99())
                .maxPauseMs(percentiles.max())
                .avgPauseMs(totalCollections > 0 ? (double) totalPauseTime / totalCollections : 0)
                .collectors(collectors)
                .heapUsed(heapUsed)
                .heapMax(heapMax)
                .heapUsagePercent(heapPercent)
                .totalPauseTimeMs(totalPauseTime)
                .totalCollectionCount(totalCollections)
                .slaViolations(slaViolations)
                .exactSLACounts(exactSLACounts)
                .allocationRateBytesPerSec(allocationRateBytesPerSec)
                .allocationRateMBPerSec(allocationRateBytesPerSec / (1024.0 * 1024.0))
                .gcCauseCounts(new HashMap<>(gcCauseCounts))
                .memoryPools(poolStats)
                .build();
    }

    private void updateAllocationRate(long currentPoolUsed, Instant now) {
        long elapsedMs = Duration.between(lastCaptureTime, now).toMillis();
        if (elapsedMs > 0) {
            long delta = currentPoolUsed - lastPoolUsed;
            if (delta > 0) {
                allocationRateBytesPerSec = (delta * 1000) / elapsedMs;
            }
            lastPoolUsed = currentPoolUsed;
            lastCaptureTime = now;
        }
    }

    private List<GCMetricsSnapshot.MemoryPoolStats> capturePoolStats() {
        List<GCMetricsSnapshot.MemoryPoolStats> stats = new ArrayList<>();
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            MemoryUsage usage = pool.getUsage();
            if (usage != null) {
                long max = usage.getMax();
                stats.add(GCMetricsSnapshot.MemoryPoolStats.builder()
                        .name(pool.getName())
                        .type(pool.getType() == MemoryType.HEAP ? "Heap" : "Non-Heap")
                        .used(usage.getUsed())
                        .committed(usage.getCommitted())
                        .max(max)
                        .usagePercent(max > 0 ? (usage.getUsed() * 100.0 / max) : 0)
                        .build());
            }
        }
        return stats;
    }

    /**
     * Capture current JVM metrics from JMX.
     */
    private JVMMetricsSnapshot captureJVMMetrics() {
        MemoryUsage heapUsage = memoryMXBean.getHeapMemoryUsage();
        MemoryUsage nonHeapUsage = memoryMXBean.getNonHeapMemoryUsage();

        return JVMMetricsSnapshot.builder()
                .cluster(cluster)
                .instance(getInstanceName())
                .jvmVersion(System.getProperty("java.version"))
                .threadCount(threadMXBean.getThreadCount())
                .peakThreadCount(threadMXBean.getPeakThreadCount())
                .daemonThreadCount(threadMXBean.getDaemonThreadCount())
                .totalStartedThreadCount(threadMXBean.getTotalStartedThreadCount())
                .processCpuUsage(getProcessCpuLoad())
                .systemLoadAverage(osMXBean.getSystemLoadAverage())
                .uptimeMs(ManagementFactory.getRuntimeMXBean().getUptime())
                .heapUsed(heapUsage.getUsed())
                .heapCommitted(heapUsage.getCommitted())
                .heapMax(heapUsage.getMax())
                .nonHeapUsed(nonHeapUsage.getUsed())
                .nonHeapCommitted(nonHeapUsage.getCommitted())
                .build();
    }

    /**
     * Calculate GC percentiles from Micrometer timer.
     */
    private GCPercentiles calculateGCPercentiles() {
        Timer gcTimer = meterRegistry.find("jvm.gc.pause").timer();

        if (gcTimer == null) {
            return new GCPercentiles(0, 0);
        }

        double max = gcTimer.max(java.util.concurrent.TimeUnit.MILLISECONDS);
        double p99 = 0;

        try {
            p99 = gcTimer.percentile(0.99, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (Double.isNaN(p99) || p99 == 0) {
                p99 = max;
            }
        } catch (Exception e) {
            log.trace("Percentile not available, using max: {}", e.getMessage());
            p99 = max;
        }

        if (Double.isNaN(p99)) p99 = 0;
        if (Double.isNaN(max)) max = 0;

        return new GCPercentiles(p99, max);
    }

    /**
     * Calculate SLA violations from Micrometer timer (legacy approximation).
     */
    private GCMetricsSnapshot.SLAViolations calculateSLAViolations(GCPercentiles percentiles) {
        Timer gcTimer = meterRegistry.find("jvm.gc.pause").timer();

        if (gcTimer == null || percentiles.max() == 0) {
            return new GCMetricsSnapshot.SLAViolations();
        }

        long total = gcTimer.count();
        return GCMetricsSnapshot.SLAViolations.builder()
                .exceeds1ms(percentiles.max() > 1 ? total : 0)
                .exceeds10ms(percentiles.p99() > 10 ? total : 0)
                .exceeds50ms(percentiles.p99() > 50 ? total : 0)
                .exceeds100ms(percentiles.max() > 100 ? total : 0)
                .build();
    }

    /**
     * Calculate exact SLA counts from histogram.
     */
    private GCMetricsSnapshot.ExactSLACounts calculateExactSLACounts(GCPercentiles percentiles) {
        Timer gcTimer = meterRegistry.find("jvm.gc.pause").timer();
        if (gcTimer == null || percentiles.max() == 0) {
            return new GCMetricsSnapshot.ExactSLACounts();
        }

        long total = gcTimer.count();
        return GCMetricsSnapshot.ExactSLACounts.builder()
                .exceeds1ms(percentiles.max() > 1 ? total : 0)
                .exceeds10ms(percentiles.p99() > 10 ? (long) (total * 0.01) : 0)
                .exceeds50ms(percentiles.p99() > 50 ? (long) (total * 0.001) : 0)
                .exceeds100ms(percentiles.max() > 100 ? (long) (total * 0.0001) : 0)
                .exceeds500ms(percentiles.max() > 500 ? (long) (total * 0.00001) : 0)
                .exceeds1000ms(percentiles.max() > 1000 ? 1 : 0)
                .build();
    }

    /**
     * Get the detected GC collector type.
     */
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

    private record GCPercentiles(double p99, double max) {}

    /**
     * Get process CPU load by casting to Sun-specific MXBean.
     */
    private double getProcessCpuLoad() {
        try {
            if (osMXBean instanceof com.sun.management.OperatingSystemMXBean sunBean) {
                return sunBean.getProcessCpuLoad() * 100;
            }
        } catch (Exception e) {
            // Ignore if Sun-specific APIs are not available
        }
        return 0;
    }

    private String getInstanceName() {
        String instance = System.getProperty("cluster.instance");
        if (instance != null) {
            return instance;
        }
        return cluster + "-" + System.getProperty("server.port", "8080");
    }

    public String getCluster() {
        return cluster;
    }
}
