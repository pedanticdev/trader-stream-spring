package com.fintech.trading.service;

import com.fintech.trading.dto.GCMetricsSnapshot;
import com.fintech.trading.dto.JVMMetricsSnapshot;
import com.fintech.trading.websocket.StressTestWebSocketHandler;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.ThreadMXBean;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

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
    private final String cluster;

    public MetricsCollectorService(MeterRegistry meterRegistry,
                                   StressTestWebSocketHandler websocketHandler) {
        this.meterRegistry = meterRegistry;
        this.websocketHandler = websocketHandler;
        this.memoryMXBean = ManagementFactory.getMemoryMXBean();
        this.threadMXBean = ManagementFactory.getThreadMXBean();
        this.osMXBean = ManagementFactory.getOperatingSystemMXBean();
        this.gcBeans = ManagementFactory.getGarbageCollectorMXBeans();

        // Determine cluster from system property or default to local
        this.cluster = System.getProperty("cluster.type", "local");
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
        MemoryUsage heapUsage = memoryMXBean.getHeapMemoryUsage();
        long heapUsed = heapUsage.getUsed();
        long heapMax = heapUsage.getMax();
        double heapPercent = (heapMax > 0) ? (heapUsed * 100.0) / heapMax : 0;

        // Collect per-GC stats from JMX
        var collectors = gcBeans.stream()
                .map(bean -> {
                    long count = bean.getCollectionCount();
                    long time = bean.getCollectionTime();
                    return GCMetricsSnapshot.GCCollectorStats.builder()
                            .name(bean.getName())
                            .collectionCount(count)
                            .collectionTimeMs(time)
                            .avgPauseMs(count > 0 ? (double) time / count : 0)
                            .lastPauseMs(0) // JMX doesn't provide individual pause times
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

        return GCMetricsSnapshot.builder()
                .cluster(cluster)
                .instance(getInstanceName())
                .jvmType(System.getProperty("java.vm.name"))
                .p99PauseMs(percentiles.p99())
                .maxPauseMs(percentiles.max())
                .collectors(collectors)
                .heapUsed(heapUsed)
                .heapMax(heapMax)
                .heapUsagePercent(heapPercent)
                .totalPauseTimeMs(totalPauseTime)
                .totalCollectionCount(totalCollections)
                .slaViolations(slaViolations)
                .build();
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
     *
     * <p>Micrometer's jvm.gc.pause timer records individual GC pause times.
     * Returns the p99 and max values.</p>
     */
    private GCPercentiles calculateGCPercentiles() {
        Timer gcTimer = meterRegistry.find("jvm.gc.pause").timer();

        if (gcTimer == null) {
            return new GCPercentiles(0, 0);
        }

        double max = gcTimer.max(java.util.concurrent.TimeUnit.MILLISECONDS);
        double p99 = 0;

        // Try to get percentile from timer (works with some registries)
        // With Prometheus registry, percentiles are calculated on query side
        try {
            p99 = gcTimer.percentile(0.99, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (Double.isNaN(p99) || p99 == 0) {
                // Fall back to max value if percentile not available
                p99 = max;
            }
        } catch (Exception e) {
            log.trace("Percentile not available, using max: {}", e.getMessage());
            p99 = max;
        }

        // Handle NaN case
        if (Double.isNaN(p99)) p99 = 0;
        if (Double.isNaN(max)) max = 0;

        return new GCPercentiles(p99, max);
    }

    /**
     * Calculate SLA violations from Micrometer timer.
     *
     * <p>Micrometer's jvm.gc.pause timer records individual GC pause times
     * with histogram support. We query the percentiles to count violations.</p>
     */
    private GCMetricsSnapshot.SLAViolations calculateSLAViolations(GCPercentiles percentiles) {
        Timer gcTimer = meterRegistry.find("jvm.gc.pause").timer();

        if (gcTimer == null || percentiles.p99() == 0) {
            return new GCMetricsSnapshot.SLAViolations();
        }

        // Approximate violations from percentiles
        return GCMetricsSnapshot.SLAViolations.builder()
                .exceeds1ms(percentiles.max() > 1 ? gcTimer.count() : 0)
                .exceeds10ms(percentiles.p99() > 10 ? gcTimer.count() : 0)
                .exceeds50ms(percentiles.p99() > 50 ? gcTimer.count() : 0)
                .exceeds100ms(percentiles.max() > 100 ? gcTimer.count() : 0)
                .build();
    }

    /**
     * Record for GC percentile values.
     */
    private record GCPercentiles(double p99, double max) {}

    /**
     * Get process CPU load by casting to Sun-specific MXBean.
     * Returns 0 if the operation is not supported.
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

    /**
     * Get instance name from system properties or construct from hostname.
     */
    private String getInstanceName() {
        String instance = System.getProperty("cluster.instance");
        if (instance != null) {
            return instance;
        }
        return cluster + "-" + System.getProperty("server.port", "8080");
    }

    /**
     * Get cluster identifier.
     */
    public String getCluster() {
        return cluster;
    }
}
