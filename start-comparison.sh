#!/bin/bash

set -e

ARGS=("$@")
MONITORING=false

for arg in "${ARGS[@]}"; do
    case $arg in
        all)
            MONITORING=true
            ;;
        --help|-h)
            echo "Usage: ./start-comparison.sh [all]"
            echo ""
            echo "  (no args)  - Start C4 and G1 clusters (apps only)"
            echo "  all        - Include full monitoring stack (Prometheus/Grafana/Loki)"
            echo ""
            echo "Examples:"
            echo "  ./start-comparison.sh           # Apps only"
            echo "  ./start-comparison.sh all       # With monitoring"
            echo ""
            exit 0
            ;;
    esac
done

echo "======================================================"
echo "  TradeStreamSpring - JVM Performance Comparison"
echo "  C4 vs G1GC Side-by-Side Demo"
echo "======================================================"
echo ""

# Check if Docker is installed
if ! command -v docker &> /dev/null; then
    echo "Docker is not installed"
    echo "Please install Docker Desktop from: https://www.docker.com/products/docker-desktop"
    exit 1
fi

# Check if Docker Compose is available
if ! docker compose version &> /dev/null && ! docker-compose --version &> /dev/null; then
    echo "Docker Compose is not installed"
    echo "Please install Docker Compose from: https://docs.docker.com/compose/install/"
    exit 1
fi

# Use docker compose (v2) or docker-compose (v1)
run_compose() {
    if docker compose version &> /dev/null; then
        docker compose "$@"
    else
        docker-compose "$@"
    fi
}

echo "Docker is installed"
echo "Docker Compose is installed"
echo ""

# Create base monitoring directory structure for logs
mkdir -p monitoring/logs/{c4-{1,2,3},g1-{1,2,3}}

if [ "$MONITORING" = true ]; then
    echo "Mode: Full deployment with monitoring stack"
    # Create full monitoring directory structure
    mkdir -p monitoring/{prometheus,grafana/{provisioning/{datasources,dashboards},dashboards},loki,promtail,jmx-exporter}
else
    echo "Mode: Application clusters only"
    mkdir -p monitoring/jmx-exporter
fi

# Download JMX Exporter if not present
if [ ! -f "monitoring/jmx-exporter/jmx_prometheus_javaagent-1.0.1.jar" ]; then
    echo "Downloading JMX Prometheus Exporter 1.0.1..."
    mkdir -p monitoring/jmx-exporter
    wget -q -O monitoring/jmx-exporter/jmx_prometheus_javaagent-1.0.1.jar \
        https://repo1.maven.org/maven2/io/prometheus/jmx/jmx_prometheus_javaagent/1.0.1/jmx_prometheus_javaagent-1.0.1.jar
    echo "JMX Exporter downloaded"
fi

# Create networks
echo "Creating Docker networks..."
docker network create trader-network 2>/dev/null || echo "Network trader-network already exists"
docker network create monitoring 2>/dev/null || echo "Network monitoring already exists"

echo "Networks ready"

# Build Docker images
echo "Building Docker images..."
docker build -t trader-stream-spring:c4 -f Dockerfile.scale .
docker build -t trader-stream-spring:g1 -f Dockerfile.scale.standard .
echo "Images built"

if [ "$MONITORING" = true ]; then
    # Start monitoring stack
    echo "Starting monitoring stack (Prometheus, Grafana, Loki)..."
    run_compose -f docker-compose-monitoring.yml up -d
    echo "Monitoring stack started"

    # Wait for monitoring to be ready
    echo "Waiting for monitoring stack to initialize..."
    sleep 10
fi

# Start C4 cluster
echo "Starting Azul C4 cluster (ports 8080-8083)..."
run_compose -f docker-compose-c4.yml up -d
echo "C4 cluster started"

# Start G1 cluster
echo "Starting G1GC cluster (ports 9080-9083)..."
run_compose -f docker-compose-g1.yml up -d
echo "G1 cluster started"

# Wait for clusters to be ready
echo "Waiting for clusters to initialize..."
sleep 10

# Check cluster status
echo ""
echo "Checking cluster status..."
echo ""
echo "C4 Cluster Status:"
curl -s http://localhost:8081/actuator/health 2>/dev/null && echo "  Instance 1: UP" || echo "  Instance 1: Not ready yet"
curl -s http://localhost:8082/actuator/health 2>/dev/null && echo "  Instance 2: UP" || echo "  Instance 2: Not ready yet"
curl -s http://localhost:8083/actuator/health 2>/dev/null && echo "  Instance 3: UP" || echo "  Instance 3: Not ready yet"
echo ""
echo "G1 Cluster Status:"
curl -s http://localhost:9081/actuator/health 2>/dev/null && echo "  Instance 1: UP" || echo "  Instance 1: Not ready yet"
curl -s http://localhost:9082/actuator/health 2>/dev/null && echo "  Instance 2: UP" || echo "  Instance 2: Not ready yet"
curl -s http://localhost:9083/actuator/health 2>/dev/null && echo "  Instance 3: UP" || echo "  Instance 3: Not ready yet"

echo ""
echo "======================================================"
echo "  Deployment Complete!"
echo "======================================================"
echo ""
echo "Application Endpoints:"
echo "  C4 Cluster Load Balancer: http://localhost:8080/api/v1/trading/portfolio/1"
echo "  G1 Cluster Load Balancer: http://localhost:9080/api/v1/trading/portfolio/1"
echo ""
echo "Direct Instance Access:"
echo "  C4-1: http://localhost:8081"
echo "  C4-2: http://localhost:8082"
echo "  C4-3: http://localhost:8083"
echo "  G1-1: http://localhost:9081"
echo "  G1-2: http://localhost:9082"
echo "  G1-3: http://localhost:9083"
echo ""

if [ "$MONITORING" = true ]; then
    echo "Monitoring:"
    echo "  Prometheus:     http://localhost:9090"
    echo "  Grafana:        http://localhost:3000 (admin/admin)"
    echo "  Loki:           http://localhost:3100"
    echo ""
fi

echo "Load Balancers (Traefik):"
echo "  Traefik C4:     http://localhost:8084"
echo "  Traefik G1:     http://localhost:9084"
echo ""
echo "To run stress test:"
echo "  ./stress_test.sh http://localhost:8080"
echo "  ./stress_test.sh http://localhost:9080"
echo ""
echo "To stop everything:"
echo "  ./stop-comparison.sh"
echo ""
