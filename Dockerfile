# Multi-stage Dockerfile for TradeStreamSpring
# Uses Azul Platform Prime (Zing) for Pauseless Garbage Collection demonstration

FROM maven:3-eclipse-temurin-21 AS build
WORKDIR /app

# Copy pom.xml first for better layer caching
COPY pom.xml .

RUN mvn dependency:go-offline -B

COPY src ./src

RUN mvn clean package -DskipTests

# Use Azul Platform Prime for C4 GC
FROM azul/prime:21

LABEL maintainer="TradeStreamSpring"
LABEL description="Spring Boot HFT Trading Engine with Azul C4"

WORKDIR /app

# Copy JAR file from build stage
COPY --from=build /app/target/*.jar app.jar

# Copy entrypoint script for JFR configuration
COPY docker-entrypoint.sh /usr/local/bin/
RUN chmod +x /usr/local/bin/docker-entrypoint.sh

# Install curl for healthcheck
RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*

# Create recordings directory for JFR output
RUN mkdir -p /app/recordings && chmod 777 /app/recordings

# Create logs directory
RUN mkdir -p /app/logs && chmod 777 /app/logs

EXPOSE 8080
EXPOSE 9009

# Default JVM Options for Azul Platform Prime
#
# NOTE: These JAVA_OPTS are used for single-instance deployments (start.sh script).
# For cluster deployments (start-comparison.sh), these values are overridden by
# docker-compose-{c4,g1}.yml environment variables. See those files for actual
# runtime flags in cluster mode.
#
# Azul Platform Prime uses C4 GC by default - no need to specify -XX:+UseZGC
#
# JFR is enabled by default - entrypoint script handles JFR_ENABLED environment variable
ENV JAVA_OPTS="-Xms8g \
    -Xmx8g \
    -Xlog:gc*:file=/app/gc.log:time,uptime,level,tags:filecount=5,filesize=10M \
    -XX:+UnlockDiagnosticVMOptions \
    -XX:+UnlockExperimentalVMOptions \
    -XX:+AlwaysPreTouch \
    -XX:+UseTransparentHugePages \
    -XX:+UseStringDeduplication \
    -XX:+OptimizeStringConcat \
    -Djava.net.preferIPv4Stack=true \
    -Xlog:jfr*=info"

# Set recording name for JFR
ENV RECORDING_NAME="production"

# Health check using Spring Boot Actuator
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -f http://localhost:8080/actuator/health || exit 1

# Use entrypoint to handle JFR configuration
ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]

# Run Spring Boot application
CMD java ${JAVA_OPTS} -jar /app/app.jar
