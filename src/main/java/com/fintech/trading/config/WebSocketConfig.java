package com.fintech.trading.config;

import com.fintech.trading.websocket.StressTestWebSocketHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.HandlerMapping;
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.server.support.WebSocketHandlerAdapter;

import java.util.Map;

/**
 * Configuration for WebSocket support in the stress test UI.
 *
 * <p>Registers the WebSocket handler at the {@code /ws/stress-test} endpoint
 * for real-time streaming of test progress and GC metrics.</p>
 */
@Configuration
public class WebSocketConfig {

    /**
     * Maps the WebSocket handler to the stress test endpoint.
     *
     * @param webSocketHandler The stress test WebSocket handler
     * @return Handler mapping with URL patterns
     */
    @Bean
    public HandlerMapping webSocketHandlerMapping(StressTestWebSocketHandler webSocketHandler) {
        Map<String, WebSocketHandler> map = Map.of(
                "/ws/stress-test", webSocketHandler
        );
        return new SimpleUrlHandlerMapping(map, 1); // Order 1 = high priority
    }

    /**
     * Adapter for WebSocket handler support.
     *
     * @return WebSocket handler adapter
     */
    @Bean
    public WebSocketHandlerAdapter handlerAdapter() {
        return new WebSocketHandlerAdapter();
    }
}
