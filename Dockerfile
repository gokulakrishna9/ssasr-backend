# syntax=docker/dockerfile:1
# The whole site in one image: the website (web/) is built with Node, the backend with Maven, and the run stage
# holds only the JRE, the jar and the website files (spec ssasr-single-image-and-layout, Requirement 7).
# Tests do not run here; they run with `mvn verify` and `npm test` in web/.
#
#   docker build -t ssasr-site .
#
# Behind a proxy or antivirus that re-signs HTTPS, pass its root certificate (PEM) as a build secret. It is mounted
# only for the npm and Maven steps and is not stored in the image:
#   docker build --secret id=extra_ca,src=path/to/ca.pem -t ssasr-site .

# ---------- Stage 1: the website ----------
FROM node:22-alpine AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN --mount=type=secret,id=extra_ca,target=/tmp/extra-ca.pem \
    if [ -s /tmp/extra-ca.pem ]; then export NODE_EXTRA_CA_CERTS=/tmp/extra-ca.pem; fi; \
    npm ci --no-audit --no-fund
COPY web/ ./
# tsc --noEmit and vite build. Same-origin API (VITE_API_BASE_URL unset) and the CMS on (Requirement 5.5).
RUN npm run build

# ---------- Stage 2: the backend jar ----------
# The same optional extra_ca secret: a copy of the JDK trust store with that certificate added is made in /tmp for
# the step and removed after it, so neither the certificate nor the trust store stays in a layer.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN --mount=type=secret,id=extra_ca,target=/tmp/extra-ca.pem \
    if [ -s /tmp/extra-ca.pem ]; then \
      cp "$JAVA_HOME/lib/security/cacerts" /tmp/trust.jks && \
      keytool -importcert -noprompt -alias extra-ca -file /tmp/extra-ca.pem -keystore /tmp/trust.jks -storepass changeit >/dev/null && \
      export MAVEN_OPTS="-Djavax.net.ssl.trustStore=/tmp/trust.jks -Djavax.net.ssl.trustStorePassword=changeit"; \
    fi; \
    mvn -B -q dependency:go-offline; status=$?; rm -f /tmp/trust.jks; exit $status
COPY src ./src
RUN --mount=type=secret,id=extra_ca,target=/tmp/extra-ca.pem \
    if [ -s /tmp/extra-ca.pem ]; then \
      cp "$JAVA_HOME/lib/security/cacerts" /tmp/trust.jks && \
      keytool -importcert -noprompt -alias extra-ca -file /tmp/extra-ca.pem -keystore /tmp/trust.jks -storepass changeit >/dev/null && \
      export MAVEN_OPTS="-Djavax.net.ssl.trustStore=/tmp/trust.jks -Djavax.net.ssl.trustStorePassword=changeit"; \
    fi; \
    mvn -B -q -DskipTests package; status=$?; rm -f /tmp/trust.jks; exit $status

# ---------- Stage 3: run (JRE, jar and website files only; non-root) ----------
FROM eclipse-temurin:21-jre
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/* \
 && useradd --system --uid 10001 --home-dir /app --shell /usr/sbin/nologin ssasr \
 && mkdir -p /app /data/images \
 && chown -R ssasr:ssasr /app /data
WORKDIR /app
COPY --from=build --chown=ssasr:ssasr /build/target/ssasr-backend.jar app.jar
# The website is read-only for the application user.
COPY --from=web /web/dist /app/web
USER ssasr
ENV SPRING_PROFILES_ACTIVE=prod \
    SSASR_IMAGE_DIR=/data/images \
    SSASR_WEB_DIR=/app/web
VOLUME /data/images
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD curl -fsS http://localhost:8080/actuator/health/liveness || exit 1
# Finish in-flight requests on shutdown (server.shutdown=graceful, 30 s).
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
