package com.fintech.trading.gcstress.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

/**
 * Business impact of GC pauses on trading operations.
 *
 * <p>Translates technical GC metrics into business-relevant numbers
 * that stakeholders can understand.</p>
 *
 * @param totalPauseTimeMs    Total time spent in GC pauses
 * @param missedTrades        Estimated trades that couldn't execute during pauses
 * @param estimatedRevenueLoss Revenue lost due to missed trading opportunities
 * @param potentialSlippageCost Additional cost from price slippage during pauses
 * @param availabilityPercent System availability (uptime / total time)
 * @param riskLevel           Overall risk assessment
 */
public record BusinessImpact(
    long totalPauseTimeMs,
    long missedTrades,
    BigDecimal estimatedRevenueLoss,
    BigDecimal potentialSlippageCost,
    double availabilityPercent,
    String riskLevel
) {
    /**
     * Default trading parameters for impact calculation.
     */
    private static final BigDecimal AVG_TRADE_VALUE = new BigDecimal("10000.00");
    private static final BigDecimal REVENUE_PER_TRADE = new BigDecimal("5.00");
    private static final BigDecimal SLIPPAGE_BPS = new BigDecimal("0.0005"); // 5 basis points
    private static final int DEFAULT_TRADES_PER_SECOND = 1000;

    /**
     * Calculate business impact from test metrics.
     *
     * @param startMetrics   Metrics at test start
     * @param endMetrics     Metrics at test end
     * @param tradesPerSecond Expected trading throughput
     * @param testDurationMs Total test duration
     * @return Calculated business impact
     */
    public static BusinessImpact calculate(
            GCMetrics startMetrics,
            GCMetrics endMetrics,
            int tradesPerSecond,
            long testDurationMs) {

        long pauseTimeMs = endMetrics.totalPauseTimeMs() - startMetrics.totalPauseTimeMs();

        // Missed trades = pause time * expected throughput
        long missedTrades = (long) ((pauseTimeMs / 1000.0) * tradesPerSecond);

        // Revenue loss = missed trades * revenue per trade
        BigDecimal revenueLoss = REVENUE_PER_TRADE.multiply(BigDecimal.valueOf(missedTrades));

        // Slippage during pauses (market moves against us)
        BigDecimal slippage = AVG_TRADE_VALUE
            .multiply(BigDecimal.valueOf(missedTrades))
            .multiply(SLIPPAGE_BPS);

        // Availability = (uptime / total time) * 100
        double availability = testDurationMs > 0
            ? ((testDurationMs - pauseTimeMs) / (double) testDurationMs) * 100
            : 100.0;

        String riskLevel = determineRiskLevel(availability, pauseTimeMs);

        return new BusinessImpact(
            pauseTimeMs,
            missedTrades,
            revenueLoss.setScale(2, RoundingMode.HALF_UP),
            slippage.setScale(2, RoundingMode.HALF_UP),
            Math.round(availability * 100.0) / 100.0,  // 2 decimal places
            riskLevel
        );
    }

    /**
     * Calculate with default trading parameters.
     */
    public static BusinessImpact calculate(GCMetrics startMetrics, GCMetrics endMetrics, long testDurationMs) {
        return calculate(startMetrics, endMetrics, DEFAULT_TRADES_PER_SECOND, testDurationMs);
    }

    private static String determineRiskLevel(double availability, long pauseTimeMs) {
        if (availability >= 99.99 && pauseTimeMs < 1000) {
            return "LOW";
        } else if (availability >= 99.9 && pauseTimeMs < 5000) {
            return "MEDIUM";
        } else if (availability >= 99.0 && pauseTimeMs < 30000) {
            return "HIGH";
        } else {
            return "CRITICAL";
        }
    }

    /**
     * Empty impact for tests with no pauses.
     */
    public static final BusinessImpact EMPTY = new BusinessImpact(
        0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 100.0, "LOW"
    );
}
