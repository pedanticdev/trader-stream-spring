package com.fintech.trading.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request to start a stress test against a trading endpoint.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StressTestRequest {

    /**
     * Target base URL for the stress test (e.g., http://localhost:8080).
     * If null, defaults to the current instance.
     */
    private String targetUrl;

    /**
     * User ID to use for trade requests.
     */
    private Long userId;

    /**
     * Number of concurrent requests to send.
     */
    @Builder.Default
    private Integer concurrentRequests = 100;

    /**
     * Symbol to buy (e.g., "BTC").
     */
    @Builder.Default
    private String symbol = "BTC";

    /**
     * Symbol to pay with (e.g., "USD").
     */
    @Builder.Default
    private String payWith = "USD";

    /**
     * Quantity to buy per request.
     */
    @Builder.Default
    private Double quantity = 1.0;

    /**
     * Request timeout in milliseconds.
     */
    @Builder.Default
    private Long timeoutMs = 30000L;
}
