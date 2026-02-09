#!/bin/bash

set -e

ARGS=("$@")
JVM_TYPE="${1:-azul}"
MONITORING=false

# Check if monitoring is requested
for arg in "${ARGS[@]}"; do
    case $arg in
        with-monitoring)
            MONITORING=true
            ;;
        --help|-h)
            echo "Usage: ./start.sh [azul|standard] [with-monitoring]"
            echo ""
            echo "  azul           - Start Azul Platform Prime (C4 GC) - default"
            echo "  standard       - Start Eclipse Temurin (G1GC)"
            echo "  with-monitoring - Include monitoring stack"
            echo ""
            echo "Examples:"
            echo "  ./start.sh                  # Azul C4 single instance"
            echo "  ./start.sh standard         # Standard G1GC single instance"
            echo "  ./start.sh azul with-monitoring  # Azul C4 with monitoring"
            echo ""
            exit 0
            ;;
    esac
done

echo "======================================================"
echo "  TradeStreamSpring - Single Instance"
echo "======================================================"
echo ""
echo "Configuration:"
echo "  JVM Type:   $JVM_TYPE"
echo "  Monitoring: $([ "$MONITORING" = true ] && echo "enabled" || echo "disabled")"
echo ""

# Check if Docker is installed
if ! command -v docker &> /dev/null; then
    echo "Docker is not installed"
    exit 1
fi

# Create base monitoring directory structure for logs
mkdir -p monitoring/logs/single-instance

if [ "$MONITORING" = true ]; then
    mkdir -p monitoring/{prometheus,grafana,jmx-exporter}

    # Download JMX Exporter if not present
    if [ ! -f "monitoring/jmx-exporter/jmx_prometheus_javaagent-1.0.1.jar" ]; then
        echo "Downloading JMX Prometheus Exporter 1.0.1..."
        mkdir -p monitoring/jmx-exporter
        wget -q -O monitoring/jmx-exporter/jmx_prometheus_javaagent-1.0.1.jar \
            https://repo1.maven.org/maven2/io/prometheus/jmx/jmx_prometheus_javaagent/1.0.1/jmx_prometheus_javaagent-1.0.1.jar
        echo "JMX Exporter downloaded"
    fi

    # Create networks
    docker network create trader-network 2>/dev/null || echo "Network trader-network already exists"
    docker network create monitoring 2>/dev/null || echo "Network monitoring already exists"
fi

if [ "$JVM_TYPE" = "azul" ]; then
    echo "Building Azul Platform Prime (C4) image..."
    docker build -t trader-stream-spring:c4-single -f Dockerfile .
    echo "Starting Azul C4 instance on port 8080..."
    docker run --rm --name trader-spring-single \
        -p 8080:8080 \
        -p 9010:9010 \
        -e JAVA_OPTS="-Xms8g -Xmx8g \
            -Xlog:gc*:file=/app/gc.log:time,uptime,level,tags:filecount=5,filesize=10M \
            -XX:+AlwaysPreTouch \
            -XX:+UseTransparentHugePages \
            -XX:+UseStringDeduplication \
            -XX:+OptimizeStringConcat \
            -Djava.net.preferIPv4Stack=true \
            -javaagent:/app/jmx_prometheus_javaagent.jar=9010:/app/jmx-exporter-config.yml" \
        -v ./monitoring/jmx-exporter/jmx_prometheus_javaagent-1.0.1.jar:/app/jmx_prometheus_javaagent.jar:ro \
        -v ./monitoring/jmx-exporter/jmx-exporter-config.yml:/app/jmx-exporter-config.yml:ro \
        -v ./monitoring/logs/single-instance:/app/logs \
        trader-stream-spring:c4-single
else
    echo "Building Eclipse Temurin (G1GC) image..."
    docker build -t trader-stream-spring:g1-single -f Dockerfile.standard .
    echo "Starting Eclipse Temurin G1GC instance on port 8080..."
    docker run --rm --name trader-spring-single \
        -p 8080:8080 \
        -p 9010:9010 \
        -e JAVA_OPTS="-Xms8g -Xmx8g \
            -XX:+UseG1GC \
            -XX:G1HeapRegionSize=16m \
            -XX:MaxGCPauseMillis=10 \
            -XX:InitiatingHeapOccupancyPercent=40 \
            -XX:ParallelGCThreads=12 \
            -XX:ConcGCThreads=4 \
            -XX:-ExplicitGCInvokesConcurrent \
            -Xlog:gc*:file=/app/gc.log:time,uptime,level,tags:filecount=5,filesize=10M \
            -XX:+AlwaysPreTouch \
            -XX:+UseTransparentHugePages \
            -XX:+UseStringDeduplication \
            -XX:+OptimizeStringConcat \
            -Djava.net.preferIPv4Stack=true \
            -javaagent:/app/jmx_prometheus_javaagent.jar=9010:/app/jmx-exporter-config.yml" \
        -v ./monitoring/jmx-exporter/jmx_prometheus_javaagent-1.0.1.jar:/app/jmx_prometheus_javaagent.jar:ro \
        -v ./monitoring/jmx-exporter/jmx-exporter-config.yml:/app/jmx-exporter-config.yml:ro \
        -v ./monitoring/logs/single-instance:/app/logs \
        trader-stream-spring:g1-single
fi
