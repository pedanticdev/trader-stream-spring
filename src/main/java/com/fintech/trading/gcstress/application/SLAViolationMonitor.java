package com.fintech.trading.gcstress.application;

import com.fintech.trading.gcstress.domain.event.SLAViolationEvent;
import com.fintech.trading.gcstress.domain.model.GCMetrics;
import com.fintech.trading.gcstress.domain.port.ProgressBroadcaster;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Monitors GC metrics for SLA violations and broadcasts them.
 *
 * <p>This component tracks SLA violations across test runs and
 * broadcasts real-time notifications when thresholds are exceeded.</p>
 */
@Component
public class SLAViolationMonitor {

    private final ProgressBroadcaster broadcaster;

    // Track last known violation counts to detect new violations
    private final AtomicLong lastExceeds10ms = new AtomicLong(0);
    private final AtomicLong lastExceeds50ms = new AtomicLong(0);
    private final AtomicLong lastExceeds100ms = new AtomicLong(0);

    private volatile String currentTestId;

    public SLAViolationMonitor(ProgressBroadcaster broadcaster) {
        this.broadcaster = broadcaster;
    }

    /**
     * Set the current test ID for violation events.
     */
    public void setCurrentTest(String testId) {
        this.currentTestId = testId;
    }

    /**
     * Check metrics for SLA violations and broadcast if new violations detected.
     *
     * @param metrics Current GC metrics
     */
    public void checkForViolations(GCMetrics metrics) {
        if (metrics.slaCounts() == null || currentTestId == null) {
            return;
        }

        // Check for new 100ms violations
        long current100ms = metrics.slaCounts().exceeds100ms();
        if (current100ms > lastExceeds100ms.get()) {
            broadcastViolation(100, (long) metrics.maxPauseMs(), current100ms);
            lastExceeds100ms.set(current100ms);
        }

        // Check for new 50ms violations
        long current50ms = metrics.slaCounts().exceeds50ms();
        if (current50ms > lastExceeds50ms.get()) {
            broadcastViolation(50, (long) metrics.maxPauseMs(), current50ms);
            lastExceeds50ms.set(current50ms);
        }

        // Check for new 10ms violations
        long current10ms = metrics.slaCounts().exceeds10ms();
        if (current10ms > lastExceeds10ms.get()) {
            broadcastViolation(10, (long) metrics.maxPauseMs(), current10ms);
            lastExceeds10ms.set(current10ms);
        }
    }

    private void broadcastViolation(int thresholdMs, long pauseMs, long violationCount) {
        SLAViolationEvent event = SLAViolationEvent.from(currentTestId, pauseMs, violationCount);
        if (event != null) {
            broadcaster.broadcastSLAViolation(event);
        }
    }

    /**
     * Reset violation tracking for a new test.
     */
    public void reset() {
        lastExceeds10ms.set(0);
        lastExceeds50ms.set(0);
        lastExceeds100ms.set(0);
        currentTestId = null;
    }
}
