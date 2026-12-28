# Build stage: compile and package the jar (tests run in CI and locally with `mvn verify`, not here).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

# Run stage: JRE only, non-root user.
FROM eclipse-temurin:21-jre
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/* \
 && useradd --system --uid 10001 --home-dir /app --shell /usr/sbin/nologin ssasr \
 && mkdir -p /app /data/images \
 && chown -R ssasr:ssasr /app /data
WORKDIR /app
COPY --from=build --chown=ssasr:ssasr /build/target/ssasr-backend.jar app.jar
USER ssasr

ENV SPRING_PROFILES_ACTIVE=prod \
    SSASR_IMAGE_DIR=/data/images
VOLUME /data/images
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD curl -fsS http://localhost:8080/actuator/health/liveness || exit 1

# Finish in-flight requests on shutdown (server.shutdown=graceful, 30 s).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
