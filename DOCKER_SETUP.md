# TradeStreamSpring - Docker Performance Comparison Setup

This Docker setup enables side-by-side performance comparison between **Azul Platform Prime (C4 GC)** and **Eclipse Temurin (G1GC)** for the Spring Boot HFT Trading Engine.

`★ Insight ─────────────────────────────────────`
**Spring Boot vs Jakarta EE Docker Differences:**
- Spring Boot uses executable JARs (embedded Tomcat) vs WAR files deployed to Payara Micro
- No Hazelcast clustering needed for Spring Boot (can use Spring Cloud if needed)
- JMX Exporter configuration is identical for GC metrics
- JVM tuning flags are the same (C4 vs G1GC comparison is valid)
`─────────────────────────────────────────────────`

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────┐
│                         Docker Host                              │
├─────────────────────────────────────────────────────────────────┤
│                                                                  │
│  ┌──────────────────┐         ┌──────────────────┐             │
│  │  C4 Cluster      │         │  G1 Cluster      │             │
│  │  (Azul Prime)    │         │  (Eclipse Temurin)│            │
│  │                  │         │                  │             │
│  │ ┌────┐ ┌────┐   │         │ ┌────┐ ┌────┐   │             │
│  │ │c4-1│ │c4-2│   │         │ │g1-1│ │g1-2│   │             │
│  │ └────┘ └────┘   │         │ └────┘ └────┘   │             │
│  │   8081   8082    │         │   9081   9082    │             │
│  │      │  │        │         │      │  │        │             │
│  │      └──┼────────┘         │      └──┼────────┘             │
│  │         │                  │         │                      │
│  │    ┌────▼────┐             │    ┌────▼────┐                │
│  │    │ Traefik │             │    │ Traefik │                │
│  │    │  :8080  │             │    │  :9080  │                │
│  │    └─────────┘             │    └─────────┘                │
│  └──────────────────┘         └──────────────────┘             │
│         │                              │                        │
└─────────┼──────────────────────────────┼────────────────────────┘
          │                              │
          ▼                              ▼
┌─────────────────────────────────────────────────────────────────┐
│                     Monitoring Stack                             │
├─────────────────────────────────────────────────────────────────┤
│  ┌────────────┐  ┌────────┐  ┌──────┐  ┌─────────┐            │
│  │ Prometheus │  │ Grafana│  │ Loki │  │ Promtail│            │
│  │   :9090    │  │ :3000  │  │:3100 │  │  :9080  │            │
│  └────────────┘  └────────┘  └──────┘  └─────────┘            │
└─────────────────────────────────────────────────────────────────┘
```

## Quick Start

### Cluster Comparison (Recommended)

```bash
# Start both clusters (apps only)
./start-comparison.sh

# Start both clusters with full monitoring
./start-comparison.sh all

# Run stress tests
./stress_test_cluster.sh c4    # Test C4 cluster
./stress_test_cluster.sh g1    # Test G1 cluster

# Stop everything
./stop-comparison.sh
```

### Single Instance Testing

```bash
# Start Azul Prime (C4) instance
./start.sh azul

# Start Eclipse Temurin (G1GC) instance
./start.sh standard

# Run original stress test
./stress_test.sh
```

## Docker Images

| Image | Description | Base Image | GC |
|-------|-------------|------------|-----|
| `trader-stream-spring:c4` | Azul Prime single instance | `azul/prime:21` | C4 |
| `trader-stream-spring:g1` | Eclipse Temurin single instance | `eclipse-temurin:21` | G1GC |
| `trader-stream-spring:c4-single` | Azul Prime cluster | `azul/prime:21` | C4 |
| `trader-stream-spring:g1-single` | Eclipse Temurin cluster | `eclipse-temurin:21` | G1GC |

## Port Mapping

### C4 Cluster (Azul Prime)
| Service | Port | Description |
|---------|------|-------------|
| Traefik Load Balancer | 8080 | Application endpoint |
| Traefik Dashboard | 8084 | Traefik UI |
| C4 Instance 1 | 8081 | Direct instance access |
| C4 Instance 2 | 8082 | Direct instance access |
| C4 Instance 3 | 8083 | Direct instance access |
| C4 JMX Exporter 1 | 9010 | Prometheus metrics |
| C4 JMX Exporter 2 | 9011 | Prometheus metrics |
| C4 JMX Exporter 3 | 9012 | Prometheus metrics |

### G1 Cluster (Eclipse Temurin)
| Service | Port | Description |
|---------|------|-------------|
| Traefik Load Balancer | 9080 | Application endpoint |
| Traefik Dashboard | 9084 | Traefik UI |
| G1 Instance 1 | 9081 | Direct instance access |
| G1 Instance 2 | 9082 | Direct instance access |
| G1 Instance 3 | 9083 | Direct instance access |
| G1 JMX Exporter 1 | 9013 | Prometheus metrics |
| G1 JMX Exporter 2 | 9014 | Prometheus metrics |
| G1 JMX Exporter 3 | 9015 | Prometheus metrics |

### Monitoring Stack
| Service | Port | Credentials |
|---------|------|-------------|
| Prometheus | 9090 | - |
| Grafana | 3000 | admin/admin |
| Loki | 3100 | - |

## JVM Configuration

### Azul Platform Prime (C4)
```
-Xms4g -Xmx4g (cluster) / -Xms8g -Xmx8g (single)
-XX:+AlwaysPreTouch
-XX:+UseTransparentHugePages
-XX:+UseStringDeduplication
-XX:+OptimizeStringConcat
```

### Eclipse Temurin (G1GC)
```
-Xms4g -Xmx4g (cluster) / -Xms8g -Xmx8g (single)
-XX:+UseG1GC
-XX:G1HeapRegionSize=16m
-XX:MaxGCPauseMillis=10
-XX:InitiatingHeapOccupancyPercent=40
-XX:ParallelGCThreads=12
-XX:ConcGCThreads=4
-XX:-ExplicitGCInvokesConcurrent
-XX:+AlwaysPreTouch
-XX:+UseTransparentHugePages
-XX:+UseStringDeduplication
-XX:+OptimizeStringConcat
```

## Key Metrics to Monitor

### Garbage Collection
- `jvm_gc_collection_count` - Total GC collections
- `jvm_gc_collection_time_ms` - Total GC time
- `jvm_memory_pool_used` - Memory pool usage

### Application
- HTTP request throughput
- Response latency (via Traefik metrics)
- Thread pool utilization

## Testing Scenarios

### Stress Test
```bash
# Test C4 cluster with 100 concurrent requests
./stress_test_cluster.sh c4

# Test G1 cluster with 100 concurrent requests
./stress_test_cluster.sh g1

# Test specific instance with 200 requests
./stress_test_cluster.sh http://localhost:8081 200
```

### Manual API Testing
```bash
# Health check (Actuator)
curl http://localhost:8080/actuator/health

# Check portfolio (GET)
curl http://localhost:8080/api/v1/trading/portfolio/1

# Execute trade (POST)
curl -X POST http://localhost:8080/api/v1/trading/execute \
  -H "Content-Type: application/json" \
  -d '{"userId": 1, "symbol": "BTC", "payWith": "USD", "quantity": 1.0}'
```

## File Structure

```
trader-stream-spring/
├── Dockerfile                    # Azul Prime (single)
├── Dockerfile.standard           # Eclipse Temurin (single)
├── Dockerfile.scale              # Azul Prime (cluster)
├── Dockerfile.scale.standard     # Eclipse Temurin (cluster)
├── docker-compose-c4.yml         # C4 cluster
├── docker-compose-g1.yml         # G1 cluster
├── docker-compose-monitoring.yml # Monitoring stack
├── docker-entrypoint.sh          # JFR configuration
├── start-comparison.sh           # Cluster deployment
├── stop-comparison.sh            # Cluster teardown
├── start.sh                      # Single instance deployment
├── stress_test.sh                # Original stress test
├── stress_test_cluster.sh        # Cluster stress test
└── monitoring/
    ├── jmx-exporter/
    │   ├── jmx-exporter-config.yml
    │   └── jmx_prometheus_javaagent-1.0.1.jar (auto-downloaded)
    ├── prometheus/
    │   └── prometheus.yml
    ├── grafana/
    │   └── provisioning/
    │       ├── datasources/
    │       └── dashboards/
    ├── loki/
    │   └── loki-config.yml
    └── promtail/
        └── promtail-config.yml
```

## Expected Results

### Stress Test (100 concurrent requests)
- **Successes**: 2 transactions (2 BTC purchased = $100,000)
- **Failures**: 98 transactions (insufficient funds)
- **Throughput**: Measure requests/second
- **GC Behavior**: Compare pause times between C4 and G1GC

## Troubleshooting

### Container won't start
```bash
# Check logs
docker logs trader-spring-c4-1

# Check health status
docker inspect trader-spring-c4-1 | jq '.[0].State.Health'
```

### Networks not found
```bash
# Create networks manually
docker network create trader-network
docker network create monitoring
```

### Port conflicts
```bash
# Check what's using the port
lsof -i :8080

# Stop conflicting containers
docker stop $(docker ps -q)
```

## Performance Comparison Notes

1. **Azul C4**: Designed for pauseless GC, consistent latency
2. **G1GC**: Standard OpenJDK collector, may have noticeable pause times
3. **Spring Boot overhead**: Framework initialization time affects startup metrics
4. **H2 Database**: In-memory database reduces I/O compared to external DBs

## References

- [Azul Platform Prime Documentation](https://www.azul.com/products/azul-prime/)
- [G1GC Documentation](https://docs.oracle.com/en/java/javase/21/gctuning/garbage-first-garbage-collector.html)
- [Spring Boot Docker Guide](https://spring.io/guides/topicals/spring-boot-docker)
