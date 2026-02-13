package com.fintech.trading.gcstress.domain.port;

import com.fintech.trading.gcstress.domain.event.SLAViolationEvent;
import com.fintech.trading.gcstress.domain.event.TestProgressEvent;
import com.fintech.trading.gcstress.domain.model.GCMetrics;

/**
 * Port for broadcasting test progress to external listeners.
 *
 * <p>Decouples the test orchestration from WebSocket/HTTP delivery.</p>
 */
public interface ProgressBroadcaster {

    /**
     * Broadcast a test progress event.
     *
     * @param event Progress event to broadcast
     */
    void broadcast(TestProgressEvent event);

    /**
     * Broadcast GC metrics update.
     *
     * @param metrics Current GC metrics
     */
    void broadcastGCMetrics(GCMetrics metrics);

    /**
     * Broadcast an SLA violation event.
     *
     * @param event SLA violation details
     */
    void broadcastSLAViolation(SLAViolationEvent event);

    /**
     * Broadcast test start notification.
     *
     * @param testId Test identifier
     * @param message Start message
     */
    void broadcastTestStart(String testId, String message);

    /**
     * Broadcast test completion notification.
     *
     * @param testId Test identifier
     * @param message Completion message
     */
    void broadcastTestComplete(String testId, String message);

    /**
     * Broadcast test error notification.
     *
     * @param testId Test identifier
     * @param error Error message
     */
    void broadcastTestError(String testId, String error);

    /**
     * Get the number of connected listeners.
     *
     * @return Connection count
     */
    int getConnectionCount();
}
