# ===== Stage 1: Build =====
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app

# Copy Gradle wrapper & config
COPY gradle gradle
COPY gradlew .
COPY build.gradle settings.gradle gradle.properties ./

# Make gradlew executable
RUN chmod +x gradlew

# Download dependencies (cached layer)
RUN ./gradlew dependencies --no-daemon || true

# Copy source code
COPY src src

# Build JAR (skip tests for faster build)
RUN ./gradlew bootJar --no-daemon -x test

# ===== Stage 2: Run =====
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S vsat && adduser -S vsat -G vsat \
    && mkdir -p /var/lib/vsat-media \
    && chown -R vsat:vsat /var/lib/vsat-media
COPY --from=build /app/build/libs/*.jar app.jar
RUN chown vsat:vsat app.jar
USER vsat

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS:--Xms256m -Xmx1536m -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError -Duser.timezone=UTC} -jar app.jar"]
