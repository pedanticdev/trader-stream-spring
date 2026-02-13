package com.fintech.trading.gcstress.application;

import com.fintech.trading.gcstress.domain.model.BusinessImpact;
import com.fintech.trading.gcstress.domain.model.GCMetrics;
import com.fintech.trading.gcstress.domain.model.TestResult;
import org.springframework.stereotype.Component;

/**
 * Service for calculating business impact of GC pauses.
 *
 * <p>Translates technical GC metrics into business-relevant numbers.</p>
 */
@Component
public class BusinessImpactCalculator {

    /**
     * Calculate business impact from a completed test result.
     *
     * @param result Completed test result
     * @return Business impact calculation
     */
    public BusinessImpact calculate(TestResult result) {
        if (result.startMetrics() == null || result.endMetrics() == null) {
            return BusinessImpact.EMPTY;
        }

        long durationMs = java.time.Duration.between(
            result.startMetrics().timestamp(),
            result.endMetrics().timestamp()
        ).toMillis();

        if (durationMs <= 0) {
            durationMs = result.configuration().measurementDuration().toMillis();
        }

        return BusinessImpact.calculate(
            result.startMetrics(),
            result.endMetrics(),
            result.configuration().concurrentThreads() * 100,  // Estimate trades/sec from threads
            durationMs
        );
    }

    /**
     * Calculate business impact from raw metrics.
     *
     * @param startMetrics   Metrics at test start
     * @param endMetrics     Metrics at test end
     * @param tradesPerSecond Expected trading throughput
     * @param testDurationMs Total test duration
     * @return Business impact calculation
     */
    public BusinessImpact calculate(
            GCMetrics startMetrics,
            GCMetrics endMetrics,
            int tradesPerSecond,
            long testDurationMs) {

        if (startMetrics == null || endMetrics == null) {
            return BusinessImpact.EMPTY;
        }

        return BusinessImpact.calculate(startMetrics, endMetrics, tradesPerSecond, testDurationMs);
    }
}
