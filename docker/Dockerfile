# syntax=docker/dockerfile:1
# ===========================================================================
# SmartHire backend - multi-stage build.
#
# Stage 1 compiles the fat jar with the full Maven image; stage 2 throws that
# toolchain away and ships only a JRE. The runtime image is not a root shell
# with a jar bolted on: it runs as a dedicated unprivileged user, because a
# container escape that lands you as root inside a container is one step from
# the host.
#
# Build and run the whole stack from the repository root:
#
#   docker compose up --build
#
# ===========================================================================

# ---------------------------------------------------------------------------
# Stage 1 - build
# ---------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

# Dependencies first, sources second. Docker caches a layer per COPY, so an
# edit to a .java file reuses the downloaded-dependencies layer and the build
# does not re-resolve the internet on every change.
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Tests are skipped here on purpose: `mvn verify` already ran them in CI, and
# the Testcontainers suite needs a Docker daemon — which does not exist inside
# this build container (BuildKit has no daemon of its own).
RUN mvn -B package -DskipTests

# ---------------------------------------------------------------------------
# Stage 2 - runtime
# ---------------------------------------------------------------------------
FROM eclipse-temurin:17-jre

# A fixed, unprivileged uid. Creating the user here rather than relying on the
# base image's default keeps the numeric id identical across base-image
# updates, so a bind-mounted volume's ownership does not silently change.
RUN useradd --system --uid 1001 --no-create-home nonroot

WORKDIR /app

# The jar is copied by explicit name rather than a wildcard: an ambiguous
# glob silently picks whichever jar the shell happened to expand first.
COPY --from=build /workspace/target/smarthire-0.0.1-SNAPSHOT.jar app.jar

USER nonroot

# The JVM must be told the container's memory budget, or it sizes its heap
# from the host's RAM and the OOM killer ends the process instead of a
# predictable OutOfMemoryError in the logs.
ENTRYPOINT ["java", \
    "-XX:MaxRAMPercentage=75.0", \
    "-Djava.security.egd=file:/dev/./urandom", \
    "-jar", "app.jar"]

EXPOSE 8080
