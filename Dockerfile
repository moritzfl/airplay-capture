# syntax=docker/dockerfile:1

# The jar is the same for every platform: build it once, natively, instead of again under arm64
# emulation (which took 16 minutes per release).
# Keep the build and runtime images on the same LTS as packaging/Dockerfile.runtime.
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk@sha256:ce2ef9d2d67a68de5e196d4de9d743327c44a10b57fe02ec39f572c652cacfd3 AS build
WORKDIR /src
COPY gradle gradle
COPY gradlew gradlew
COPY settings.gradle.kts build.gradle.kts ./
RUN ./gradlew --no-daemon --version > /dev/null
COPY src src
RUN ./gradlew --no-daemon bootJar -x test && cp build/libs/*.jar /src/app.jar

FROM eclipse-temurin:25-jre@sha256:4ed132f6832e9804b123e89a849a7b4502756ae64a4ee08ebab939d9d5d0a9fa

RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --home /app recorder

WORKDIR /app
COPY --from=build /src/app.jar /app/app.jar

ENV AIRPLAY_CAPTURE_DATA=/data \
    AIRPLAY_CAPTURE_WEB_PORT=8080

RUN mkdir -p /data && chown -R recorder:recorder /data /app
USER recorder
VOLUME ["/data"]
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
