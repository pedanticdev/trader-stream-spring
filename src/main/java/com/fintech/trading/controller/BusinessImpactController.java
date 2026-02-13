package com.fintech.trading.controller;

import com.fintech.trading.gcstress.application.BusinessImpactCalculator;
import com.fintech.trading.gcstress.domain.model.BusinessImpact;
import com.fintech.trading.gcstress.domain.model.GCMetrics;
import com.fintech.trading.gcstress.domain.port.MetricsCollector;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

/**
 * REST API for business impact calculations.
 */
@RestController
@RequestMapping("/api/v1/business-impact")
public class BusinessImpactController {

    private final BusinessImpactCalculator calculator;
    private final MetricsCollector metricsCollector;

    public BusinessImpactController(BusinessImpactCalculator calculator, MetricsCollector metricsCollector) {
        this.calculator = calculator;
        this.metricsCollector = metricsCollector;
    }

    /**
     * Calculate business impact for given parameters.
     */
    @PostMapping("/calculate")
    public Mono<BusinessImpactResponse> calculate(@RequestBody BusinessImpactRequest request) {
        return Mono.fromSupplier(() -> {
            // Get current metrics for live calculation
            GCMetrics currentMetrics = metricsCollector.captureGCMetrics();

            // Create simulated start/end metrics based on request
            GCMetrics startMetrics = new GCMetrics(
                Instant.now().minusMillis(request.testDurationMs()),
                currentMetrics.cluster(),
                currentMetrics.instance(),
                currentMetrics.collectorType(),
                currentMetrics.heapUsed(),
                currentMetrics.heapMax(),
                currentMetrics.heapUsagePercent(),
                currentMetrics.poolMetrics(),
                0, 0, 0, 0, 0, 0,
                0, 0,
                Map.of(),
                currentMetrics.slaCounts(),
                currentMetrics.collectors()
            );

            BusinessImpact impact = calculator.calculate(
                startMetrics,
                currentMetrics,
                request.tradesPerSecond(),
                request.testDurationMs()
            );

            return new BusinessImpactResponse(
                impact.totalPauseTimeMs(),
                impact.missedTrades(),
                impact.estimatedRevenueLoss().toString(),
                impact.potentialSlippageCost().toString(),
                impact.availabilityPercent(),
                impact.riskLevel()
            );
        });
    }

    /**
     * Get current business impact estimate based on live metrics.
     */
    @GetMapping("/current")
    public Mono<BusinessImpactResponse> getCurrentImpact(
            @RequestParam(defaultValue = "1000") int tradesPerSecond,
            @RequestParam(defaultValue = "60000") long testDurationMs) {

        return Mono.fromSupplier(() -> {
            GCMetrics metrics = metricsCollector.captureGCMetrics();

            // Create baseline metrics with zero pauses
            GCMetrics baseline = new GCMetrics(
                metrics.timestamp().minusMillis(testDurationMs),
                metrics.cluster(),
                metrics.instance(),
                metrics.collectorType(),
                metrics.heapUsed(),
                metrics.heapMax(),
                metrics.heapUsagePercent(),
                metrics.poolMetrics(),
                0, 0, 0, 0, 0, 0,
                0, 0,
                Map.of(),
                metrics.slaCounts(),
                metrics.collectors()
            );

            BusinessImpact impact = calculator.calculate(baseline, metrics, tradesPerSecond, testDurationMs);

            return new BusinessImpactResponse(
                impact.totalPauseTimeMs(),
                impact.missedTrades(),
                impact.estimatedRevenueLoss().toString(),
                impact.potentialSlippageCost().toString(),
                impact.availabilityPercent(),
                impact.riskLevel()
            );
        });
    }

    /**
     * Request for business impact calculation.
     */
    public record BusinessImpactRequest(
        int tradesPerSecond,
        long testDurationMs
    ) {}

    /**
     * Response with business impact metrics.
     */
    public record BusinessImpactResponse(
        long totalPauseTimeMs,
        long missedTrades,
        String estimatedRevenueLoss,
        String potentialSlippageCost,
        double availabilityPercent,
        String riskLevel
    ) {}
}
