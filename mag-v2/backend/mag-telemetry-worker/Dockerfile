# mag-telemetry-worker：遥测 Outbox 消费者（阶段1）
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag

COPY mag-telemetry-worker/target/mag-telemetry-worker.jar /app/mag-telemetry-worker.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8086

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-telemetry-worker.jar"]
