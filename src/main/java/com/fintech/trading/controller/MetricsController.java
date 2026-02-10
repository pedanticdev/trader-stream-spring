package com.fintech.trading.controller;

import com.fintech.trading.service.ClusterProxyService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * REST controller for fetching metrics from clusters.
 *
 * <p>Acts as a gateway to C4 and G1 clusters, allowing the UI to fetch
 * metrics without worrying about specific cluster URLs.</p>
 */
@RestController
@RequestMapping("/metrics")
public class MetricsController {

    private final ClusterProxyService clusterProxyService;

    public MetricsController(ClusterProxyService clusterProxyService) {
        this.clusterProxyService = clusterProxyService;
    }

    /**
     * Get GC metrics from a specific cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @return GC metrics
     */
    @GetMapping("/{cluster}/gc")
    public Mono<ResponseEntity<Map<String, Object>>> getGCMetrics(@PathVariable String cluster) {
        return clusterProxyService.getGCMetrics(cluster)
                .map(ResponseEntity::ok);
    }

    /**
     * Get heap metrics from a specific cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @return Heap metrics
     */
    @GetMapping("/{cluster}/heap")
    public Mono<ResponseEntity<Map<String, Object>>> getHeapMetrics(@PathVariable String cluster) {
        return clusterProxyService.getHeapMetrics(cluster)
                .map(ResponseEntity::ok);
    }

    /**
     * Get health status from a specific cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @return Health status
     */
    @GetMapping("/{cluster}/health")
    public Mono<ResponseEntity<Map<String, Object>>> getHealthStatus(@PathVariable String cluster) {
        return clusterProxyService.getHealthStatus(cluster)
                .map(ResponseEntity::ok);
    }

    /**
     * Get Prometheus metrics from a specific cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @return Prometheus text format metrics
     */
    @GetMapping(value = "/{cluster}/prometheus", produces = MediaType.TEXT_PLAIN_VALUE)
    public Mono<ResponseEntity<String>> getPrometheusMetrics(@PathVariable String cluster) {
        return clusterProxyService.getPrometheusMetrics(cluster)
                .map(ResponseEntity::ok);
    }

    /**
     * Get metrics from both clusters for comparison.
     *
     * @return Map with "c4" and "g1" keys
     */
    @GetMapping("/both")
    public Mono<ResponseEntity<Map<String, Map<String, Object>>>> getBothClustersMetrics() {
        return clusterProxyService.getBothClustersMetrics()
                .map(ResponseEntity::ok);
    }

    /**
     * Get portfolio from a specific cluster.
     *
     * @param cluster Either "c4" or "g1"
     * @param userId User ID
     * @return Portfolio data
     */
    @GetMapping("/{cluster}/portfolio/{userId}")
    public Mono<ResponseEntity<Map<String, Object>>> getPortfolio(
            @PathVariable String cluster,
            @PathVariable Long userId) {
        return clusterProxyService.getPortfolio(cluster, userId)
                .map(ResponseEntity::ok);
    }
}
