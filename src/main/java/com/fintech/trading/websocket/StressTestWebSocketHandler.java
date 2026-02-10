package com.fintech.trading.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket handler for real-time stress test updates and GC metrics broadcasting.
 *
 * <p>This handler maintains WebSocket sessions and broadcasts messages to all connected
 * clients. Messages are JSON-encoded with a type field for client-side routing.</p>
 *
 * <p>Supported message types:</p>
 * <ul>
 *   <li>TEST_PROGRESS - Stress test progress updates</li>
 *   <li>TEST_COMPLETE - Test completion notification</li>
 *   <li>TEST_ERROR - Test failure notification</li>
 *   <li>GC_METRICS - GC pause statistics</li>
 *   <li>JVM_METRICS - General JVM metrics</li>
 *   <li>CLUSTER_METRICS - Cluster-wide metrics</li>
 * </ul>
 */
@Component
public class StressTestWebSocketHandler implements WebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(StressTestWebSocketHandler.class);

    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    public StressTestWebSocketHandler() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }

    @Override
    public Mono<Void> handle(WebSocketSession session) {
        String sessionId = session.getId();
        sessions.put(sessionId, session);

        log.info("WebSocket session opened: {} (total sessions: {})", sessionId, sessions.size());

        // Send welcome message
        broadcast("INFO", Map.of(
                "message", "Connected to stress test monitor",
                "sessionId", sessionId,
                "timestamp", java.time.Instant.now()
        ));

        return session.receive()
                .doFinally(signalType -> {
                    sessions.remove(sessionId);
                    log.info("WebSocket session closed: {} (signal: {}, remaining: {})",
                            sessionId, signalType, sessions.size());
                })
                .then();
    }

    /**
     * Broadcast a message to all connected WebSocket sessions.
     *
     * @param type Message type identifier for client-side routing
     * @param payload Message payload (will be JSON-encoded)
     */
    public void broadcast(String type, Object payload) {
        if (sessions.isEmpty()) {
            return;
        }

        try {
            String message = objectMapper.writeValueAsString(new MessageWrapper(type, payload));
            sessions.values().forEach(session -> {
                try {
                    session.send(Mono.just(session.textMessage(message)))
                            .subscribe(
                                    unused -> {},
                                    error -> log.warn("Failed to send to session {}: {}", session.getId(), error.getMessage())
                            );
                } catch (Exception e) {
                    log.warn("Error sending message to session {}: {}", session.getId(), e.getMessage());
                }
            });
        } catch (Exception e) {
            log.error("Failed to serialize broadcast message: {}", e.getMessage());
        }
    }

    /**
     * Get the current number of connected sessions.
     */
    public int getSessionCount() {
        return sessions.size();
    }

    /**
     * Message wrapper for WebSocket communication.
     *
     * @param type Message type
     * @param data Message payload
     */
    private record MessageWrapper(String type, Object data) {
    }
}
