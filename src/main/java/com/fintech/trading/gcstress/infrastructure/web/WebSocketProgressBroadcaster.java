package com.fintech.trading.gcstress.infrastructure.web;

import com.fintech.trading.gcstress.domain.event.SLAViolationEvent;
import com.fintech.trading.gcstress.domain.event.TestProgressEvent;
import com.fintech.trading.gcstress.domain.model.GCMetrics;
import com.fintech.trading.gcstress.domain.port.ProgressBroadcaster;
import com.fintech.trading.websocket.StressTestWebSocketHandler;

import java.util.HashMap;
import java.util.Map;

/**
 * WebSocket-based implementation of progress broadcasting.
 *
 * <p>Bridges the domain layer to the existing WebSocket infrastructure.</p>
 */
public class WebSocketProgressBroadcaster implements ProgressBroadcaster {

    private final StressTestWebSocketHandler webSocketHandler;

    public WebSocketProgressBroadcaster(StressTestWebSocketHandler webSocketHandler) {
        this.webSocketHandler = webSocketHandler;
    }

    @Override
    public void broadcast(TestProgressEvent event) {
        if (webSocketHandler.getSessionCount() == 0) {
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("testId", event.testId());
        data.put("phase", event.phase().name());
        data.put("completedRequests", event.completedRequests());
        data.put("totalRequests", event.totalRequests());
        data.put("successfulRequests", event.successfulRequests());
        data.put("failedRequests", event.failedRequests());
        data.put("progressPercent", event.progressPercent());
        data.put("message", event.message());

        if (event.currentMetrics() != null) {
            data.put("gcMetrics", toMetricsMap(event.currentMetrics()));
        }

        webSocketHandler.broadcast("TEST_PROGRESS", data);
    }

    @Override
    public void broadcastGCMetrics(GCMetrics metrics) {
        if (webSocketHandler.getSessionCount() == 0) {
            return;
        }

        webSocketHandler.broadcast("GC_METRICS", toMetricsMap(metrics));
    }

    @Override
    public void broadcastTestStart(String testId, String message) {
        Map<String, Object> data = new HashMap<>();
        data.put("testId", testId);
        data.put("message", message);
        webSocketHandler.broadcast("TEST_START", data);
    }

    @Override
    public void broadcastTestComplete(String testId, String message) {
        Map<String, Object> data = new HashMap<>();
        data.put("testId", testId);
        data.put("message", message);
        webSocketHandler.broadcast("TEST_COMPLETE", data);
    }

    @Override
    public void broadcastTestError(String testId, String error) {
        Map<String, Object> data = new HashMap<>();
        data.put("testId", testId);
        data.put("error", error);
        webSocketHandler.broadcast("TEST_ERROR", data);
    }

    @Override
    public void broadcastSLAViolation(SLAViolationEvent event) {
        if (webSocketHandler.getSessionCount() == 0 || event == null) {
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("testId", event.testId());
        data.put("thresholdMs", event.thresholdMs());
        data.put("pauseTimeMs", event.pauseTimeMs());
        data.put("severity", event.severity());
        data.put("violationCount", event.violationCount());
        data.put("timestamp", event.timestamp().toString());

        webSocketHandler.broadcast("SLA_VIOLATION", data);
    }

    @Override
    public int getConnectionCount() {
        return webSocketHandler.getSessionCount();
    }

    private Map<String, Object> toMetricsMap(GCMetrics metrics) {
        Map<String, Object> map = new HashMap<>();
        map.put("cluster", metrics.cluster());
        map.put("instance", metrics.instance());
        map.put("collectorType", metrics.collectorType());
        map.put("heapUsed", metrics.heapUsed());
        map.put("heapMax", metrics.heapMax());
        map.put("heapUsagePercent", metrics.heapUsagePercent());
        map.put("totalPauseTimeMs", metrics.totalPauseTimeMs());
        map.put("totalCollectionCount", metrics.totalCollectionCount());
        map.put("p99PauseMs", metrics.p99PauseMs());
        map.put("p999PauseMs", metrics.p999PauseMs());
        map.put("maxPauseMs", metrics.maxPauseMs());
        map.put("avgPauseMs", metrics.avgPauseMs());
        map.put("allocationRateMBPerSec", metrics.allocationRateMBPerSec());
        map.put("gcCauseCounts", metrics.gcCauseCounts());

        if (metrics.slaCounts() != null) {
            Map<String, Long> sla = new HashMap<>();
            sla.put("exceeds1ms", metrics.slaCounts().exceeds1ms());
            sla.put("exceeds10ms", metrics.slaCounts().exceeds10ms());
            sla.put("exceeds50ms", metrics.slaCounts().exceeds50ms());
            sla.put("exceeds100ms", metrics.slaCounts().exceeds100ms());
            sla.put("exceeds500ms", metrics.slaCounts().exceeds500ms());
            sla.put("exceeds1000ms", metrics.slaCounts().exceeds1000ms());
            map.put("slaCounts", sla);
        }

        return map;
    }
}
