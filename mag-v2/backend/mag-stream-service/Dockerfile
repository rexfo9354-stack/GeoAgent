# mag-stream-service：遥测与流在线 API（回执在任务服务，快照与引导页在 mag-server，落库工人仍是 mag-telemetry-worker）
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag

COPY mag-stream-service/target/mag-stream-service.jar /app/mag-stream-service.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8098

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-stream-service.jar"]
