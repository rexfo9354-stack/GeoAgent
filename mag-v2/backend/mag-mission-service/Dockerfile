# mag-mission-service：任务 API + DispatchWorker（阶段1）
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag

COPY mag-mission-service/target/mag-mission-service.jar /app/mag-mission-service.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8087

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-mission-service.jar"]
