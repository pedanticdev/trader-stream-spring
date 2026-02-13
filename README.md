# HFT Trading Execution Engine

A low-latency trading execution engine with **GC benchmarking capabilities**. Built with Spring WebFlux and R2DBC for reactive, non-blocking performance. Compare garbage collector behavior under realistic trading workloads.

## Features

### Trading Engine
- **Reactive Stack**: Spring WebFlux + R2DBC for non-blocking I/O
- **Concurrency Control**: Pessimistic locking for ACID compliance
- **Numerical Precision**: `BigDecimal` for financial calculations

### GC Benchmarking Platform
- **Real-time Metrics**: JMX-based GC monitoring with WebSocket streaming
- **8 Allocation Patterns**: Target specific GC behaviors
- **Cluster Comparison**: Side-by-side C4 vs G1 performance analysis
- **Automatic JVM Detection**: Identifies actual GC in use (G1, C4, ZGC, Shenandoah)

## Quick Start

```bash
# Build
mvn clean package

# Run
mvn spring-boot:run

# Access
open http://localhost:8080
```

## Web Interface

| Page | URL | Description |
|------|-----|-------------|
| Home | `/` | Landing page with cluster health status |
| Trade | `/trade` | Execute trades and view portfolio |
| GC Stress | `/stress` | Memory pressure testing with configurable patterns |
| Compare | `/compare` | Side-by-side cluster comparison |

## API Endpoints

### Trading

```bash
# Execute a trade
POST /api/v1/trading/execute
Content-Type: application/json

{
  "userId": 1,
  "symbol": "BTC",
  "payWith": "USD",
  "quantity": 0.001
}

# Get portfolio
GET /api/v1/trading/portfolio/{userId}

# List assets
GET /api/v1/trading/assets

# Get cluster info (JVM/GC detection)
GET /api/v1/trading/cluster-info
```

### Stress Testing

```bash
# Start stress test
POST /stress-test/start
Content-Type: application/json

{
  "targetUrl": "http://localhost:8080",
  "userId": 1,
  "concurrentRequests": 1000,
  "symbol": "BTC",
  "payWith": "USD",
  "quantity": 0.001,
  "durationSeconds": 60,
  "warmupSeconds": 10,
  "allocationMode": "STEADY_LOAD"
}

# Cancel running test
POST /stress-test/cancel

# Get status
GET /stress-test/status
```

## Allocation Modes

| Mode | Description | Targets |
|------|-------------|---------|
| `STEADY_LOAD` | Constant allocation rate | General GC pressure |
| `PROMOTION_STORM` | Rapid object promotion to old gen | Old gen collection |
| `FRAGMENTATION` | Varied object sizes | Memory fragmentation |
| `CROSS_GEN_REFS` | Cross-generational references | Write barriers |
| `HUMONGOUS_OBJECT` | 1-4 MB objects | G1 humongous regions |
| `METASPACE_PRESSURE` | Dynamic class loading | Metaspace GC |
| `DIRECT_MEMORY` | Off-heap ByteBuffers | Direct buffer pressure |
| `SAFEPOINT_STRESS` | Thread count oscillation | Time-to-safepoint |

## Architecture

```
src/main/java/com/fintech/trading/
├── controller/          # REST endpoints and view routes
├── service/             # Business logic
├── gcstress/
│   ├── domain/          # Core abstractions
│   │   ├── model/       # AllocationMode, GCMetrics, TestConfiguration
│   │   ├── port/        # Interfaces (AllocationStrategy, MetricsCollector)
│   │   └── event/       # TestProgressEvent
│   ├── application/     # Use cases
│   │   ├── AllocationStrategyRegistry.java
│   │   ├── DefaultTestOrchestrator.java
│   │   └── MetricsAggregator.java
│   ├── infrastructure/  # Implementations
│   │   ├── allocation/  # 8 allocation strategy implementations
│   │   ├── metrics/     # JMX collectors, pool trackers
│   │   └── web/         # WebSocket broadcaster
│   └── config/          # Spring configuration
├── repository/          # R2DBC repositories
├── domain/              # Trading domain entities
└── dto/                 # Data transfer objects
```

## Metrics Collected

- **GC Pauses**: P99, max, average, total count/time
- **Memory**: Heap usage per pool, allocation rate (MB/s)
- **SLA Violations**: Pauses exceeding 1ms, 10ms, 50ms, 100ms, 500ms, 1000ms
- **GC Causes**: Tracking by cause (Allocation Failure, System.gc, etc.)
- **JVM Info**: Collector type, vendor, version

## Docker Deployment

```bash
# Build image
docker build -t trader-stream-spring .

# Run single instance
docker run -p 8080:8080 trader-stream-spring

# Run cluster comparison (requires docker-compose)
docker-compose -f docker-compose-c4.yml up -d
docker-compose -f docker-compose-g1.yml up -d
```

## Configuration

Key properties in `application.properties`:

```properties
# Server
server.port=8080

# Cluster identification (optional - auto-detected from JMX)
cluster.type=${CLUSTER_TYPE:local}
cluster.instance=${CLUSTER_INSTANCE:1}

# Database
spring.r2dbc.url=r2dbc:postgresql://localhost:5432/trading
```

## Swagger UI

Interactive API documentation available at:
```
http://localhost:8080/swagger-ui/index.html
```

## Technology Stack

- **Java 21**: Records, sealed interfaces, pattern matching
- **Spring Boot 3**: WebFlux, R2DBC, Actuator
- **PostgreSQL**: Reactive via R2DBC
- **Thymeleaf**: Server-side rendering
- **Chart.js**: Real-time visualization
- **Micrometer**: Metrics with Prometheus support
