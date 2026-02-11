package com.fintech.trading.gcstress.domain.port;

import com.fintech.trading.gcstress.domain.event.TestProgressEvent;
import com.fintech.trading.gcstress.domain.model.TestConfiguration;
import com.fintech.trading.gcstress.domain.model.TestResult;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Port for orchestrating GC stress tests.
 *
 * <p>Manages the test lifecycle including warmup, measurement, and cooldown phases.</p>
 */
public interface TestOrchestrator {

    /**
     * Run a GC stress test with the given configuration.
     *
     * <p>Returns a Flux that emits progress events during the test,
     * then completes with the final result.</p>
     *
     * @param configuration Test configuration
     * @return Flux of progress events
     */
    Flux<TestProgressEvent> runTest(TestConfiguration configuration);

    /**
     * Get the final result of a completed test.
     *
     * @param testId Test identifier
     * @return Test result or empty if not found
     */
    Mono<TestResult> getTestResult(String testId);

    /**
     * Cancel a running test.
     *
     * @param testId Test identifier
     * @return Empty mono on success
     */
    Mono<Void> cancelTest(String testId);

    /**
     * Check if a test is currently running.
     *
     * @return true if a test is active
     */
    boolean isRunning();

    /**
     * Get the current running test ID, if any.
     *
     * @return Current test ID or null
     */
    String getCurrentTestId();
}
