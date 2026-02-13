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
    private final AtomicInteger droppedCount = new AtomicInteger(0);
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
        droppedCount.set(0);
        activeRequests.set(0);

        String testId = UUID.randomUUID().toString();
        currentTestId = testId;
        currentState = StressTestStatus.TestState.RUNNING;

        // Determine target URL and cluster
        String targetUrl = request.getTargetUrl() != null
                ? request.getTargetUrl()
                : getDefaultTargetUrl();

        String cluster = determineCluster(targetUrl);

        // Determine total requests for status
        int totalRequests = request.isDurationBased()
                ? request.getDurationSeconds() * request.getRequestsPerSecond()
                : request.getConcurrentRequests();

        StressTestStatus initialStatus = StressTestStatus.builder()
                .testId(testId)
                .state(StressTestStatus.TestState.STARTED)
                .totalRequests(totalRequests)
                .targetUrl(targetUrl)
                .cluster(cluster)
                .startTime(Instant.now())
                .build();

        // Broadcast initial status
        websocketHandler.broadcast("TEST_START", initialStatus);

        // Start memory pressure using the configured allocation mode
        MemoryPressureService.AllocationMode allocationMode = parseAllocationMode(request.getAllocationMode());
        memoryPressureService.startPressure(allocationMode);
        log.info("Started stress test {} with allocation mode: {}", testId, allocationMode);

        // Start the load test in the background
        Mono<Void> loadTest = request.isDurationBased()
                ? runDurationBasedLoadTest(testId, request, targetUrl, cluster)
                : runCountBasedLoadTest(testId, request, targetUrl, cluster);

        loadTest
                .doOnTerminate(() -> memoryPressureService.stopPressure())
                .subscribe();

        return Mono.just(initialStatus);
    }

    /**
     * Parse allocation mode from string.
     */
    private MemoryPressureService.AllocationMode parseAllocationMode(String modeName) {
        if (modeName == null || modeName.isBlank()) {
            return MemoryPressureService.AllocationMode.CROSS_GEN_REFS;
        }
        try {
            return MemoryPressureService.AllocationMode.valueOf(modeName.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Unknown allocation mode '{}', using CROSS_GEN_REFS", modeName);
            return MemoryPressureService.AllocationMode.CROSS_GEN_REFS;
        }
    }

    /**
     * Run duration-based load test.
     */
    private Mono<Void> runDurationBasedLoadTest(String testId, StressTestRequest request,
                                                 String targetUrl, String cluster) {
        WebClient webClient = webClientBuilder.baseUrl(targetUrl).build();

        Duration testDuration = Duration.ofSeconds(request.getDurationSeconds());
        int requestsPerSecond = request.getRequestsPerSecond();
        long intervalMs = 1000L / requestsPerSecond;

        log.info("Starting duration-based test: {}s at {} req/sec", request.getDurationSeconds(), requestsPerSecond);

        return Flux.interval(Duration.ofMillis(intervalMs))
                .onBackpressureDrop(tick -> droppedCount.incrementAndGet())
                .take(testDuration)
                .flatMap(i -> executeTrade(webClient, request, cluster)
                        .doOnSuccess(v -> {
                            successCount.incrementAndGet();
                            activeRequests.decrementAndGet();
                        })
                        .doOnError(e -> {
                            failureCount.incrementAndGet();
                            activeRequests.decrementAndGet();
                        })
                        .onErrorResume(e -> Mono.empty()),
                        request.getMaxConcurrency())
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
     * Run count-based load test (legacy behavior).
     */
    private Mono<Void> runCountBasedLoadTest(String testId, StressTestRequest request,
                                              String targetUrl, String cluster) {
        WebClient webClient = webClientBuilder
                .baseUrl(targetUrl)
                .build();

        int totalRequests = request.getConcurrentRequests();
        int progressThreshold = Math.max(1, totalRequests / 10);

        return Flux.range(0, totalRequests)
                .flatMap(i -> executeTrade(webClient, request, cluster)
                        .doOnSuccess(v -> {
                            int successes = successCount.incrementAndGet();
                            activeRequests.decrementAndGet();

                            if (successes % progressThreshold == 0 || successes == totalRequests) {
                                broadcastProgress(testId, targetUrl, cluster);
                            }
                        })
                        .doOnError(e -> {
                            failureCount.incrementAndGet();
                            activeRequests.decrementAndGet();
                            log.debug("Trade failed: {}", e.getMessage());
                        })
                        .onErrorResume(e -> Mono.empty())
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
                .droppedCount(droppedCount.get())
                .activeRequests(0)
                .totalRequests(successCount.get() + failureCount.get())
                .endTime(Instant.now())
                .targetUrl(targetUrl)
                .cluster(cluster)
                .build();

        websocketHandler.broadcast("TEST_COMPLETE", status);
        log.info("Test completed: {} successes, {} failures, {} dropped",
                successCount.get(), failureCount.get(), droppedCount.get());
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
                .droppedCount(droppedCount.get())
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
        memoryPressureService.stopPressure();
        broadcastCancel(currentTestId);

        return Mono.empty();
    }

    private void broadcastCancel(String testId) {
        StressTestStatus status = StressTestStatus.builder()
                .testId(testId)
                .state(StressTestStatus.TestState.CANCELLED)
                .successCount(successCount.get())
                .failureCount(failureCount.get())
                .droppedCount(droppedCount.get())
                .endTime(Instant.now())
                .build();

        websocketHandler.broadcast("TEST_CANCEL", status);
    }

    /**
     * Determine cluster from target URL.
     */
    private String determineCluster(String targetUrl) {
        if (targetUrl.contains(":808") || targetUrl.contains(":908")) {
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
