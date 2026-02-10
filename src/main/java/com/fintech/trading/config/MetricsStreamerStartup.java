package com.fintech.trading.config;

import com.fintech.trading.service.MetricsCollectorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Component that starts metrics streaming when the application is ready.
 *
 * <p>This ensures GC and JVM metrics collection begins immediately after startup,
 * providing data for the WebSocket broadcasting.</p>
 */
@Component
public class MetricsStreamerStartup {

    private static final Logger log = LoggerFactory.getLogger(MetricsStreamerStartup.class);

    private final MetricsCollectorService metricsCollectorService;

    public MetricsStreamerStartup(MetricsCollectorService metricsCollectorService) {
        this.metricsCollectorService = metricsCollectorService;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(1)
    public void startMetricsStreaming() {
        log.info("Starting metrics streaming for cluster: {}", metricsCollectorService.getCluster());

        // Subscribe to metrics streams to keep them active
        metricsCollectorService.streamGCMetrics()
                .doOnSubscribe(sub -> log.info("GC metrics streaming started"))
                .doOnError(e -> log.error("GC metrics streaming error: {}", e.getMessage()))
                .onErrorResume(e -> reactor.core.publisher.Flux.empty())
                .subscribe();

        metricsCollectorService.streamJVMMetrics()
                .doOnSubscribe(sub -> log.info("JVM metrics streaming started"))
                .doOnError(e -> log.error("JVM metrics streaming error: {}", e.getMessage()))
                .onErrorResume(e -> reactor.core.publisher.Flux.empty())
                .subscribe();
    }
}
