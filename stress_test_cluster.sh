#!/bin/bash

# Stress test script for cluster deployments
# Usage: ./stress_test_cluster.sh [c4|g1|url]
#
# Examples:
#   ./stress_test_cluster.sh c4          # Test C4 cluster via load balancer
#   ./stress_test_cluster.sh g1          # Test G1 cluster via load balancer
#   ./stress_test_cluster.sh http://localhost:8080  # Test specific URL

BASE_URL="${1:-c4}"
CONCURRENT_REQUESTS="${2:-100}"

case "$BASE_URL" in
    c4)
        URL="http://localhost:8080"
        CLUSTER_NAME="Azul C4"
        ;;
    g1)
        URL="http://localhost:9080"
        CLUSTER_NAME="Eclipse Temurin G1"
        ;;
    http*)
        URL="$BASE_URL"
        CLUSTER_NAME="Custom URL"
        ;;
    *)
        echo "Usage: ./stress_test_cluster.sh [c4|g1|url] [concurrent_requests]"
        echo ""
        echo "Examples:"
        echo "  ./stress_test_cluster.sh c4          # Test C4 cluster (100 requests)"
        echo "  ./stress_test_cluster.sh g1 200      # Test G1 cluster (200 requests)"
        echo "  ./stress_test_cluster.sh http://localhost:8081  # Test specific instance"
        exit 1
        ;;
esac

echo "======================================================"
echo "  HFT Stress Test - $CLUSTER_NAME"
echo "======================================================"
echo ""
echo "Target URL: $URL"
echo "Concurrent Requests: $CONCURRENT_REQUESTS"
echo ""
echo "Test Scenario:"
echo "  - Each request: Buy 1 BTC ($50,000)"
echo "  - Initial balance: $100,000 USD"
echo "  - Expected: 2 successes, 98 failures (insufficient funds)"
echo ""
echo "Starting stress test..."
echo "------------------------------------------------------"

# We will spawn N concurrent requests
START_TIME=$(date +%s)

for i in $(seq 1 $CONCURRENT_REQUESTS)
do
   (
     response=$(curl -s -w "\nHTTP_STATUS:%{http_code}" -X POST "$URL/api/v1/trading/execute" \
       -H "Content-Type: application/json" \
       -d '{"userId": 1, "symbol": "BTC", "payWith": "USD", "quantity": 1.0}')

     echo "Trade #$i: $response"
   ) &
done

# Wait for all background requests to finish
wait

END_TIME=$(date +%s)
DURATION=$((END_TIME - START_TIME))

echo "------------------------------------------------------"
echo "TEST COMPLETE"
echo "------------------------------------------------------"
echo "Duration: ${DURATION}s"
echo "Throughput: $(echo "scale=2; $CONCURRENT_REQUESTS / $DURATION" | bc) requests/second"
echo ""
echo "Checking final balance..."
curl -s "$URL/api/v1/trading/portfolio/1" | json_pp
echo ""
