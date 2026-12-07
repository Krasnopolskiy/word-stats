# syntax=docker/dockerfile:1

# ---- build stage: compile the application with the Gradle wrapper ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src

# The wrapper and the build files come first, so Docker reuses the dependency
# download layer when only the sources change.
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties gradle.lockfile ./
COPY gradle ./gradle
RUN ./gradlew --no-daemon downloadDependencies

# Only the application sources: the tests already ran in the pipeline.
COPY src/main ./src/main
RUN ./gradlew --no-daemon bootJar \
    && java -Djarmode=tools -jar build/libs/word-stats.jar extract --layers --launcher --destination build/extracted

# ---- runtime stage: a JRE and the application layers, nothing else ----
FROM eclipse-temurin:21-jre-alpine AS runtime

# The pipeline passes the image tag (sha-<commit>); /actuator/info reports it.
ARG APP_VERSION=dev
LABEL org.opencontainers.image.title="word-stats" \
      org.opencontainers.image.description="Counts lines, words and frequent words of a text, keeps the results in PostgreSQL" \
      org.opencontainers.image.source="https://github.com/Krasnopolskiy/word-stats" \
      org.opencontainers.image.version="${APP_VERSION}"

# Patch the base image's Alpine packages: its published tag can lag behind
# security fixes (busybox, openssl), and the image scan blocks fixable HIGH ones.
RUN apk upgrade --no-cache \
    && addgroup -S -g 10001 app \
    && adduser -S -u 10001 -G app app
WORKDIR /app

# Layers from the least to the most often changed one.
COPY --from=build /src/build/extracted/dependencies/ ./
COPY --from=build /src/build/extracted/spring-boot-loader/ ./
COPY --from=build /src/build/extracted/snapshot-dependencies/ ./
COPY --from=build /src/build/extracted/application/ ./

ENV APP_VERSION=${APP_VERSION}
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=3 \
    CMD ["wget", "-qO", "/dev/null", "http://127.0.0.1:8080/actuator/health"]
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
