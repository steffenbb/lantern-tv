# syntax=docker/dockerfile:1
# lantern-tv-api. Build context: the api/ folder.
FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY model model
COPY server server
RUN ./gradlew --no-daemon -q :server:installDist

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 lantern && mkdir -p /data && chown lantern /data
WORKDIR /app
COPY --from=build /src/server/build/install/server /app
USER lantern
ENV PORT=8080 \
    DATA_DIR=/data \
    JAVA_OPTS="-Xmx256m -XX:MaxMetaspaceSize=96m -XX:ReservedCodeCacheSize=48m -Xss512k -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
CMD ["/app/bin/server"]
