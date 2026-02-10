package com.fintech.trading.service;

import com.fintech.trading.dto.StressTestRequest;
import com.fintech.trading.dto.StressTestStatus;
import com.fintech.trading.websocket.StressTestWebSocketHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Service for orchestrating stress tests against trading endpoints.
 *
 * <p>Generates concurrent load using reactive WebClient, tracks progress,
 * and broadcasts updates via WebSocket.</p>
 */
@Service
public class StressTestService {

    private static final Logger log = LoggerFactory.getLogger(StressTestService.class);

    private final WebClient.Builder webClientBuilder;
    private final StressTestWebSocketHandler websocketHandler;
    private final MetricsCollectorService metricsCollector;
    private final MemoryPressureService memoryPressureService;

    // Current test state (atomic for thread-safe updates)
    private final AtomicInteger successCount = new AtomicInteger(0);
    private final AtomicInteger failureCount = new AtomicInteger(0);
    private final AtomicLong activeRequests = new AtomicLong(0);
    private volatile String currentTestId = null;
    private volatile StressTestStatus.TestState currentState = StressTestStatus.TestState.IDLE;

    public StressTestService(WebClient.Builder webClientBuilder,
                             StressTestWebSocketHandler websocketHandler,
                             MetricsCollectorService metricsCollector,
                             MemoryPressureService memoryPressureService) {
        this.webClientBuilder = webClientBuilder;
        this.websocketHandler = websocketHandler;
        this.metricsCollector = metricsCollector;
        this.memoryPressureService = memoryPressureService;
    }

    /**
     * Start a stress test with the given configuration.
     *
     * @param request Test configuration
     * @return Initial status
     */
    public Mono<StressTestStatus> startTest(StressTestRequest request) {
        // Only allow one test at a time
        if (currentState == StressTestStatus.TestState.RUNNING) {
            return Mono.just(StressTestStatus.builder()
                    .testId(currentTestId)
                    .state(StressTestStatus.TestState.FAILED)
                    .errorMessage("A test is already running")
                    .build());
        }

        // Reset counters
        successCount.set(0);
        failureCount.set(0);
        activeRequests.set(0);

        String testId = UUID.randomUUID().toString();
        currentTestId = testId;
        currentState = StressTestStatus.TestState.RUNNING;

        // Determine target URL and cluster
        String targetUrl = request.getTargetUrl() != null
                ? request.getTargetUrl()
                : getDefaultTargetUrl();

        String cluster = determineCluster(targetUrl);

        StressTestStatus initialStatus = StressTestStatus.builder()
                .testId(testId)
                .state(StressTestStatus.TestState.STARTED)
                .totalRequests(request.getConcurrentRequests())
                .targetUrl(targetUrl)
                .cluster(cluster)
                .startTime(Instant.now())
                .build();

        // Broadcast initial status
        websocketHandler.broadcast("TEST_START", initialStatus);

        // Start memory pressure to stress GC during the test
        // Use CROSS_GEN_REFS to specifically highlight G1 vs C4 differences
        memoryPressureService.startPressure(MemoryPressureService.AllocationMode.CROSS_GEN_REFS);

        // Start the load test in the background
        runLoadTest(testId, request, targetUrl, cluster)
                .doOnTerminate(() -> memoryPressureService.stopPressure())
                .subscribe();

        return Mono.just(initialStatus);
    }

    /**
     * Run the actual load test.
     */
    private Mono<Void> runLoadTest(String testId, StressTestRequest request,
                                   String targetUrl, String cluster) {
        WebClient webClient = webClientBuilder
                .baseUrl(targetUrl)
                .build();

        int totalRequests = request.getConcurrentRequests();
        int progressThreshold = Math.max(1, totalRequests / 10); // Broadcast every 10%

        return Flux.range(0, totalRequests)
                .flatMap(i -> executeTrade(webClient, request, cluster)
                        .doOnSuccess(v -> {
                            int successes = successCount.incrementAndGet();
                            long remaining = activeRequests.decrementAndGet();

                            // Broadcast progress at thresholds
                            if (successes % progressThreshold == 0 || successes == totalRequests) {
                                broadcastProgress(testId, targetUrl, cluster);
                            }
                        })
                        .doOnError(e -> {
                            failureCount.incrementAndGet();
                            activeRequests.decrementAndGet();
                            log.debug("Trade failed: {}", e.getMessage());
                        })
                        .onErrorResume(e -> Mono.empty()) // Don't propagate errors
                )
                .then()
                .doOnTerminate(() -> {
                    currentState = StressTestStatus.TestState.COMPLETED;
                    broadcastComplete(testId, targetUrl, cluster);
                })
                .doOnError(e -> {
                    currentState = StressTestStatus.TestState.FAILED;
                    broadcastError(testId, targetUrl, cluster, e.getMessage());
                });
    }

    /**
     * Execute a single trade request.
     */
    private Mono<Void> executeTrade(WebClient webClient, StressTestRequest request, String cluster) {
        activeRequests.incrementAndGet();

        return webClient.post()
                .uri("/api/v1/trading/execute")
                .bodyValue(new TradeRequest(
                        request.getUserId(),
                        request.getSymbol(),
                        request.getPayWith(),
                        request.getQuantity()
                ))
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofMillis(request.getTimeoutMs() != null ? request.getTimeoutMs() : 30000L))
                .then()
                .doOnError(e -> {
                    if (e instanceof WebClientResponseException webEx) {
                        log.trace("Trade failed with status {}: {}", webEx.getStatusCode(), webEx.getResponseBodyAsString());
                    }
                });
    }

    /**
     * Broadcast current test progress.
     */
    private void broadcastProgress(String testId, String targetUrl, String cluster) {
        StressTestStatus status = StressTestStatus.builder()
                .testId(testId)
                .state(StressTestStatus.TestState.RUNNING)
                .successCount(successCount.get())
                .failureCount(failureCount.get())
                .activeRequests(activeRequests.get())
                .totalRequests(successCount.get() + failureCount.get())
                .targetUrl(targetUrl)
                .cluster(cluster)
                .build();

        websocketHandler.broadcast("TEST_PROGRESS", status);
    }

    /**
     * Broadcast test completion.
     */
    private void broadcastComplete(String testId, String targetUrl, String cluster) {
        StressTestStatus status = StressTestStatus.builder()
                .testId(testId)
                .state(StressTestStatus.TestState.COMPLETED)
                .successCount(successCount.get())
                .failureCount(failureCount.get())
                .activeRequests(0)
                .totalRequests(successCount.get() + failureCount.get())
                .endTime(Instant.now())
                .targetUrl(targetUrl)
                .cluster(cluster)
                .build();

        websocketHandler.broadcast("TEST_COMPLETE", status);
        log.info("Test completed: {} successes, {} failures", successCount.get(), failureCount.get());
    }

    /**
     * Broadcast test error.
     */
    private void broadcastError(String testId, String targetUrl, String cluster, String error) {
        StressTestStatus status = StressTestStatus.builder()
                .testId(testId)
                .state(StressTestStatus.TestState.FAILED)
                .errorMessage(error)
                .targetUrl(targetUrl)
                .cluster(cluster)
                .endTime(Instant.now())
                .build();

        websocketHandler.broadcast("TEST_ERROR", status);
        log.error("Test failed: {}", error);
    }

    /**
     * Get current test status.
     */
    public StressTestStatus getCurrentStatus() {
        if (currentTestId == null) {
            return StressTestStatus.builder()
                    .state(StressTestStatus.TestState.IDLE)
                    .build();
        }

        return StressTestStatus.builder()
                .testId(currentTestId)
                .state(currentState)
                .successCount(successCount.get())
                .failureCount(failureCount.get())
                .activeRequests(activeRequests.get())
                .totalRequests(successCount.get() + failureCount.get())
                .cluster(metricsCollector.getCluster())
                .build();
    }

    /**
     * Cancel the currently running test.
     */
    public Mono<Void> cancelTest() {
        if (currentState != StressTestStatus.TestState.RUNNING) {
            return Mono.empty();
        }

        currentState = StressTestStatus.TestState.CANCELLED;
        broadcastCancel(currentTestId);

        return Mono.empty();
    }

    private void broadcastCancel(String testId) {
        StressTestStatus status = StressTestStatus.builder()
                .testId(testId)
                .state(StressTestStatus.TestState.CANCELLED)
                .successCount(successCount.get())
                .failureCount(failureCount.get())
                .endTime(Instant.now())
                .build();

        websocketHandler.broadcast("TEST_CANCEL", status);
    }

    /**
     * Determine cluster from target URL.
     */
    private String determineCluster(String targetUrl) {
        if (targetUrl.contains(":808") || targetUrl.contains(":908")) {
            // Extract port to determine cluster
            int portStart = targetUrl.lastIndexOf(':');
            if (portStart > 0) {
                String port = targetUrl.substring(portStart + 1, portStart + 5);
                if (port.startsWith("808")) {
                    return "c4";
                } else if (port.startsWith("908")) {
                    return "g1";
                }
            }
        }
        return "local";
    }

    /**
     * Get default target URL based on cluster.
     */
    private String getDefaultTargetUrl() {
        String cluster = metricsCollector.getCluster();
        return switch (cluster) {
            case "c4" -> "http://localhost:8080";
            case "g1" -> "http://localhost:9080";
            default -> "http://localhost:8080";
        };
    }

    /**
     * Trade request record for WebClient body.
     */
    private record TradeRequest(Long userId, String symbol, String payWith, Number quantity) {
    }
}
