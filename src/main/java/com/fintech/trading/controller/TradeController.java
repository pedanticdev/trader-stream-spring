package com.fintech.trading.controller;

import com.fintech.trading.domain.Asset;
import com.fintech.trading.dto.OrderRequest;
import com.fintech.trading.repository.AssetRepository;
import com.fintech.trading.repository.PortfolioRepository;
import com.fintech.trading.service.ExecutionService;
import com.fintech.trading.service.MetricsCollectorService;
import com.fintech.trading.service.ValuationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/trading")
public class TradeController {

    private final ExecutionService executionService;
    private final ValuationService valuationService;
    private final AssetRepository assetRepository;
    private final PortfolioRepository portfolioRepository;
    private final MetricsCollectorService metricsCollector;

    public TradeController(ExecutionService executionService,
                          ValuationService valuationService,
                          AssetRepository assetRepository,
                          PortfolioRepository portfolioRepository,
                          MetricsCollectorService metricsCollector) {
        this.executionService = executionService;
        this.valuationService = valuationService;
        this.assetRepository = assetRepository;
        this.portfolioRepository = portfolioRepository;
        this.metricsCollector = metricsCollector;
    }

    @PostMapping("/execute")
    public Mono<ResponseEntity<String>> executeOrder(@RequestBody OrderRequest request) {
        return executionService.executeMarketOrder(request)
                .map(ResponseEntity::ok)
                .onErrorResume(e -> Mono.just(ResponseEntity.badRequest().body(e.getMessage())));
    }

    @GetMapping("/portfolio/{userId}")
    public Flux<?> getPortfolio(@PathVariable Long userId) {
        return portfolioRepository.findByUserId(userId);
    }

    @GetMapping("/assets")
    public Flux<Asset> getAssets() {
        return assetRepository.findAll();
    }

    /**
     * Returns detected JVM and GC information for this instance.
     */
    @GetMapping("/cluster-info")
    public Mono<Map<String, Object>> getClusterInfo() {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        return Mono.just(Map.of(
                "cluster", metricsCollector.getCluster(),
                "collectorType", metricsCollector.getCollectorType(),
                "jvmName", System.getProperty("java.vm.name", "Unknown"),
                "jvmVersion", System.getProperty("java.version", "Unknown"),
                "jvmVendor", System.getProperty("java.vendor", "Unknown"),
                "uptimeMs", runtime.getUptime(),
                "port", System.getProperty("server.port", "8080")
        ));
    }
}
