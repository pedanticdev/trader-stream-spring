package com.fintech.trading.gcstress.config;

import com.fintech.trading.gcstress.application.AllocationStrategyRegistry;
import com.fintech.trading.gcstress.application.DefaultTestOrchestrator;
import com.fintech.trading.gcstress.domain.port.MetricsCollector;
import com.fintech.trading.gcstress.domain.port.ProgressBroadcaster;
import com.fintech.trading.gcstress.domain.port.TestOrchestrator;
import com.fintech.trading.gcstress.infrastructure.metrics.JmxMetricsCollector;
import com.fintech.trading.gcstress.infrastructure.web.WebSocketProgressBroadcaster;
import com.fintech.trading.websocket.StressTestWebSocketHandler;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Spring configuration for GC stress testing components.
 */
@Configuration
public class GCStressTestConfig {

    @Bean
    public MetricsCollector gcMetricsCollector(MeterRegistry meterRegistry) {
        String cluster = System.getProperty("cluster.type", "local");
        return new JmxMetricsCollector(meterRegistry, cluster);
    }

    @Bean
    public ProgressBroadcaster progressBroadcaster(StressTestWebSocketHandler webSocketHandler) {
        return new WebSocketProgressBroadcaster(webSocketHandler);
    }

    @Bean
    public TestOrchestrator testOrchestrator(
            AllocationStrategyRegistry strategyRegistry,
            MetricsCollector metricsCollector,
            ProgressBroadcaster progressBroadcaster,
            WebClient.Builder webClientBuilder) {
        return new DefaultTestOrchestrator(
            strategyRegistry,
            metricsCollector,
            progressBroadcaster,
            webClientBuilder
        );
    }
}
