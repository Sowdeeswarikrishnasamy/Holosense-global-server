# ── Stage 1: Compile ──────────────────────────────────────────
FROM eclipse-temurin:17-jdk-alpine AS build

WORKDIR /app

# Copy Java source
COPY HolosenseGlobalServer.java .

# Compile
RUN javac HolosenseGlobalServer.java

# ── Stage 2: Runtime (smaller image) ──────────────────────────
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# Copy compiled classes from build stage
COPY --from=build /app/*.class .

# Copy frontend + cache
COPY *.html .
COPY style.css .
COPY config.js .
COPY world_cache.txt .

# Render injects PORT env variable — must use 10000
EXPOSE 10000

CMD ["java", "HolosenseGlobalServer"]
