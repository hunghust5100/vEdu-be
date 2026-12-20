# Stage 1: Build & extract Spring Boot 4 Layered JAR
FROM maven:3.9-eclipse-temurin-25 AS builder

WORKDIR /build

# Cache Maven dependencies trước để tăng tốc các lần build sau
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B package -DskipTests \
    && java -Djarmode=tools -jar target/exam-*.jar extract \
        --layers \
        --application-filename app.jar \
        --destination extracted

# Stage 2: Minimal non-root runtime image
FROM eclipse-temurin:25-jre-alpine

RUN apk add --no-cache curl tzdata \
    && addgroup -S appgroup \
    && adduser -S appuser -G appgroup

WORKDIR /app

COPY --from=builder /build/extracted/dependencies/ ./
COPY --from=builder /build/extracted/spring-boot-loader/ ./
COPY --from=builder /build/extracted/snapshot-dependencies/ ./
COPY --from=builder /build/extracted/application/ ./

RUN chown -R appuser:appgroup /app

USER appuser

ENV JAVA_OPTS="-Xms128m -Xmx384m -XX:+UseG1GC -XX:MaxMetaspaceSize=160m -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=35s --retries=3 \
    CMD curl -sf http://127.0.0.1:8080/actuator/health/liveness || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
