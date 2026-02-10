package com.fintech.trading.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Service for proxying requests to C4 and G1 clusters.
 *
 * <p>This service acts as a gateway, allowing the UI to fetch metrics from
 * both clusters without worrying about specific URLs. It also handles
 * parsing and aggregating metrics data.</p>
 */
@Service
public class ClusterProxyService {

    private static final Logger log = LoggerFactory.getLogger(ClusterProxyService.class);

    private final WebClient c4Client;
    private final WebClient g1Client;
    private final ObjectMapper objectMapper;

    private static final String C4_BASE_URL = "http://localhost:8080";
    private static final String G1_BASE_URL = "http://localhost:9080";

    public ClusterProxyService() {
        this.c4Client = WebClient.builder()
                .baseUrl(C4_BASE_URL)
                .build();

        this.g1Client = WebClient.builder()
                .baseUrl(G1_BASE_URL)
                .build();

        this.objectMapper = new ObjectMapper();
    }

    /**
     * Get GC metrics from the specified cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @return Map containing GC metrics
     */
    public Mono<Map<String, Object>> getGCMetrics(String cluster) {
        WebClient client = getClient(cluster);

        return client.get()
                .uri("/actuator/metrics/jvm.gc.pause")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(5))
                .map(this::parseMicrometerMetrics)
                .onErrorResume(e -> {
                    log.warn("Failed to fetch GC metrics from {}: {}", cluster, e.getMessage());
                    return Mono.just(Map.of(
                            "error", true,
                            "message", "Cluster unavailable: " + cluster
                    ));
                });
    }

    /**
     * Get heap memory metrics from the specified cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @return Map containing heap metrics
     */
    public Mono<Map<String, Object>> getHeapMetrics(String cluster) {
        WebClient client = getClient(cluster);

        return client.get()
                .uri("/actuator/metrics/jvm.memory.used")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(5))
                .map(this::parseMicrometerMetrics)
                .onErrorResume(e -> {
                    log.warn("Failed to fetch heap metrics from {}: {}", cluster, e.getMessage());
                    return Mono.just(Map.of(
                            "error", true,
                            "message", "Cluster unavailable: " + cluster
                    ));
                });
    }

    /**
     * Get all Prometheus metrics from the specified cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @return Prometheus text format metrics
     */
    public Mono<String> getPrometheusMetrics(String cluster) {
        WebClient client = getClient(cluster);

        return client.get()
                .uri("/actuator/prometheus")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(5))
                .onErrorResume(e -> {
                    log.warn("Failed to fetch Prometheus metrics from {}: {}", cluster, e.getMessage());
                    return Mono.just("# Error fetching metrics from " + cluster);
                });
    }

    /**
     * Get health status from the specified cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @return Health status JSON
     */
    public Mono<Map<String, Object>> getHealthStatus(String cluster) {
        WebClient client = getClient(cluster);

        return client.get()
                .uri("/actuator/health")
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(5))
                .map(this::parseHealthJson)
                .onErrorResume(e -> {
                    log.warn("Failed to fetch health status from {}: {}", cluster, e.getMessage());
                    return Mono.just(Map.of(
                            "status", "DOWN",
                            "error", true
                    ));
                });
    }

    /**
     * Get portfolio from the specified cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @param userId User ID for portfolio
     * @return Portfolio data
     */
    public Mono<Map<String, Object>> getPortfolio(String cluster, Long userId) {
        WebClient client = getClient(cluster);

        return client.get()
                .uri("/api/v1/trading/portfolio/{userId}", userId)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(5))
                .map(this::parsePortfolioJson)
                .onErrorResume(e -> {
                    log.warn("Failed to fetch portfolio from {}: {}", cluster, e.getMessage());
                    return Mono.just(Map.of(
                            "error", true,
                            "message", "Failed to fetch portfolio"
                    ));
                });
    }

    /**
     * Get metrics from both clusters for comparison.
     *
     * @return Map with "c4" and "g1" keys containing respective metrics
     */
    public Mono<Map<String, Map<String, Object>>> getBothClustersMetrics() {
        return Mono.zip(
                getGCMetrics("c4"),
                getGCMetrics("g1")
        )
        .map(tuple -> Map.of(
                "c4", tuple.getT1(),
                "g1", tuple.getT2()
        ));
    }

    /**
     * Get the appropriate WebClient for the cluster.
     */
    private WebClient getClient(String cluster) {
        return switch (cluster.toLowerCase()) {
            case "c4" -> c4Client;
            case "g1" -> g1Client;
            default -> throw new IllegalArgumentException("Unknown cluster: " + cluster);
        };
    }

    /**
     * Parse Micrometer metrics JSON response.
     */
    private Map<String, Object> parseMicrometerMetrics(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            Map<String, Object> result = new HashMap<>();

            String name = root.has("name") ? root.get("name").asText() : "unknown";
            result.put("name", name);

            if (root.has("measurements")) {
                JsonNode measurements = root.get("measurements");
                Map<String, Double> values = new HashMap<>();
                measurements.forEach(m -> {
                    String stat = m.get("statistic").asText();
                    double value = m.get("value").asDouble();
                    values.put(stat, value);
                });
                result.put("measurements", values);
            }

            if (root.has("availableTags")) {
                result.put("availableTags", root.get("availableTags").toString());
            }

            return result;
        } catch (Exception e) {
            log.error("Failed to parse metrics JSON: {}", e.getMessage());
            return Map.of("error", true, "raw", json);
        }
    }

    /**
     * Parse health check JSON response.
     */
    private Map<String, Object> parseHealthJson(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            log.error("Failed to parse health JSON: {}", e.getMessage());
            return Map.of("status", "UNKNOWN", "error", true);
        }
    }

    /**
     * Parse portfolio JSON response.
     */
    private Map<String, Object> parsePortfolioJson(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            log.error("Failed to parse portfolio JSON: {}", e.getMessage());
            return Map.of("error", true, "raw", json);
        }
    }
}
