package com.fintech.trading.gcstress.application;

import com.fintech.trading.gcstress.domain.event.TestProgressEvent;
import com.fintech.trading.gcstress.domain.model.*;
import com.fintech.trading.gcstress.domain.port.AllocationStrategy;
import com.fintech.trading.gcstress.domain.port.MetricsCollector;
import com.fintech.trading.gcstress.domain.port.ProgressBroadcaster;
import com.fintech.trading.gcstress.domain.port.TestOrchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Default implementation of test orchestration.
 *
 * <p>Manages the test lifecycle including warmup, measurement, and cooldown phases.
 * Coordinates allocation strategies, metrics collection, and progress broadcasting.</p>
 */
public class DefaultTestOrchestrator implements TestOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(DefaultTestOrchestrator.class);

    private final AllocationStrategyRegistry strategyRegistry;
    private final MetricsCollector metricsCollector;
    private final ProgressBroadcaster progressBroadcaster;
    private final WebClient.Builder webClientBuilder;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile String currentTestId = null;
    private volatile TestConfiguration currentConfig = null;
    private volatile ScheduledExecutorService allocationExecutor = null;

    // Test state
    private final AtomicInteger successCount = new AtomicInteger(0);
    private final AtomicInteger failureCount = new AtomicInteger(0);
    private final AtomicLong activeRequests = new AtomicLong(0);
    private final MetricsAggregator metricsAggregator = new MetricsAggregator();

    public DefaultTestOrchestrator(
            AllocationStrategyRegistry strategyRegistry,
            MetricsCollector metricsCollector,
            ProgressBroadcaster progressBroadcaster,
            WebClient.Builder webClientBuilder) {
        this.strategyRegistry = strategyRegistry;
        this.metricsCollector = metricsCollector;
        this.progressBroadcaster = progressBroadcaster;
        this.webClientBuilder = webClientBuilder;
    }

    @Override
    public Flux<TestProgressEvent> runTest(TestConfiguration configuration) {
        if (!running.compareAndSet(false, true)) {
            return Flux.error(new IllegalStateException("A test is already running"));
        }

        String testId = UUID.randomUUID().toString();
        currentTestId = testId;
        currentConfig = configuration;

        // Reset state
        successCount.set(0);
        failureCount.set(0);
        activeRequests.set(0);
        metricsAggregator.clear();

        // Get the allocation strategy
        AllocationStrategy strategy = strategyRegistry.getStrategy(configuration.mode())
            .orElseGet(strategyRegistry::getDefaultStrategy);

        Instant startTime = Instant.now();
        GCMetrics startMetrics = metricsCollector.captureGCMetrics();
        metricsAggregator.addSample(startMetrics);

        log.info("Starting test {} with mode {}", testId, strategy.mode().name());

        return Flux.concat(
            // Broadcast test start
            Flux.just(createStartEvent(testId, configuration, startTime)),

            // Run phases
            runPhase(testId, TestPhase.WARMUP, configuration.warmupDuration(), strategy, configuration),
            runPhase(testId, TestPhase.MEASUREMENT, configuration.measurementDuration(), strategy, configuration),
            runPhase(testId, TestPhase.COOLDOWN, configuration.cooldownDuration(), strategy, configuration)
        )
        .doOnNext(event -> {
            // Capture metrics during progress events
            if (event.phase() == TestPhase.MEASUREMENT) {
                GCMetrics metrics = metricsCollector.captureGCMetrics();
                metricsAggregator.addSample(metrics);
                progressBroadcaster.broadcastGCMetrics(metrics);
            }
        })
        .doOnComplete(() -> {
            // Finalize test
            Instant endTime = Instant.now();
            GCMetrics endMetrics = metricsCollector.captureGCMetrics();

            progressBroadcaster.broadcastTestComplete(testId, "Test completed successfully");
            log.info("Test {} completed: {} successes, {} failures",
                testId, successCount.get(), failureCount.get());
        })
        .doOnError(error -> {
            progressBroadcaster.broadcastTestError(testId, error.getMessage());
            log.error("Test {} failed: {}", testId, error.getMessage());
        })
        .doFinally(signal -> {
            cleanup(strategy);
            running.set(false);
            currentTestId = null;
            currentConfig = null;
        });
    }

    private Flux<TestProgressEvent> runPhase(
            String testId,
            TestPhase phase,
            Duration duration,
            AllocationStrategy strategy,
            TestConfiguration config) {

        if (duration.isZero() || duration.isNegative()) {
            return Flux.empty();
        }

        log.info("Starting {} phase for {}", phase.getDisplayName(), duration);

        // Initialize strategy
        strategy.initialize(config.mode().liveSetSizeMB());

        // Start allocation in background
        startAllocationThreads(strategy, config);

        // If measurement phase, also start load test
        Flux<TestProgressEvent> loadTestFlux = Flux.empty();
        if (phase == TestPhase.MEASUREMENT) {
            loadTestFlux = runLoadTest(testId, config);
        }

        // Emit progress events at regular intervals
        int progressIntervalMs = 1000;
        int totalEvents = (int) (duration.toMillis() / progressIntervalMs);

        return Flux.merge(
            // Progress events
            Flux.interval(Duration.ofMillis(progressIntervalMs))
                .take(duration)
                .map(i -> createProgressEvent(testId, phase, i + 1, totalEvents)),

            // Load test (only during measurement)
            loadTestFlux
        );
    }

    private void startAllocationThreads(AllocationStrategy strategy, TestConfiguration config) {
        int threads = config.concurrentThreads();
        allocationExecutor = Executors.newScheduledThreadPool(threads);

        long bytesPerThreadPerSec = (config.mode().allocationRateMBPerSec() * 1024L * 1024L) / threads;
        long bytesPerIteration = bytesPerThreadPerSec / 10; // 10 iterations per second

        for (int i = 0; i < threads; i++) {
            allocationExecutor.scheduleAtFixedRate(
                () -> {
                    try {
                        strategy.allocate(bytesPerIteration);
                    } catch (Exception e) {
                        log.trace("Allocation error: {}", e.getMessage());
                    }
                },
                0, 100, TimeUnit.MILLISECONDS
            );
        }
    }

    private Flux<TestProgressEvent> runLoadTest(String testId, TestConfiguration config) {
        WebClient webClient = webClientBuilder
            .baseUrl(config.targetUrl())
            .build();

        Duration measurementDuration = config.measurementDuration();
        long intervalMs = 1000 / config.requestsPerSecond();

        return Flux.interval(Duration.ofMillis(intervalMs))
            .take(measurementDuration)
            .flatMap(i -> executeRequest(webClient, config))
            .map(response -> createProgressEvent(testId, TestPhase.MEASUREMENT,
                successCount.get() + failureCount.get(), -1));
    }

    private Mono<Void> executeRequest(WebClient webClient, TestConfiguration config) {
        activeRequests.incrementAndGet();

        return webClient.post()
            .uri("/api/v1/trading/execute")
            .bodyValue(new TradeRequest(
                config.userId(),
                config.symbol(),
                config.payWith(),
                config.quantity()
            ))
            .retrieve()
            .bodyToMono(String.class)
            .timeout(Duration.ofMillis(config.timeoutMs()))
            .doOnSuccess(v -> successCount.incrementAndGet())
            .doOnError(e -> failureCount.incrementAndGet())
            .doFinally(signal -> activeRequests.decrementAndGet())
            .onErrorResume(e -> Mono.empty())
            .then();
    }

    private TestProgressEvent createStartEvent(String testId, TestConfiguration config, Instant startTime) {
        return TestProgressEvent.builder()
            .testId(testId)
            .phase(TestPhase.WARMUP)
            .timestamp(startTime)
            .message("Test started with mode: " + config.mode().name())
            .build();
    }

    private TestProgressEvent createProgressEvent(String testId, TestPhase phase, long current, long total) {
        double percent = total > 0 ? (current * 100.0 / total) : 0;

        return TestProgressEvent.builder()
            .testId(testId)
            .phase(phase)
            .completedRequests(successCount.get() + failureCount.get())
            .totalRequests(total)
            .successfulRequests(successCount.get())
            .failedRequests(failureCount.get())
            .progressPercent(percent)
            .currentMetrics(metricsAggregator.getLatest())
            .message(phase.getDisplayName() + " in progress")
            .build();
    }

    private void cleanup(AllocationStrategy strategy) {
        if (allocationExecutor != null) {
            allocationExecutor.shutdownNow();
            try {
                allocationExecutor.awaitTermination(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            allocationExecutor = null;
        }

        strategy.cleanup();
    }

    @Override
    public Mono<TestResult> getTestResult(String testId) {
        if (!testId.equals(currentTestId)) {
            return Mono.empty();
        }

        return Mono.just(TestResult.builder()
            .testId(testId)
            .configuration(currentConfig)
            .successfulRequests(successCount.get())
            .failedRequests(failureCount.get())
            .totalRequests(successCount.get() + failureCount.get())
            .metricsHistory(metricsAggregator.getSamples())
            .peakMetrics(metricsAggregator.getPeakMetrics())
            .build());
    }

    @Override
    public Mono<Void> cancelTest(String testId) {
        if (!testId.equals(currentTestId)) {
            return Mono.empty();
        }

        running.set(false);
        progressBroadcaster.broadcastTestComplete(testId, "Test cancelled by user");
        return Mono.empty();
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public String getCurrentTestId() {
        return currentTestId;
    }

    private record TradeRequest(Long userId, String symbol, String payWith, Double quantity) {}
}
