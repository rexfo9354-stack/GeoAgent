# mag-alarm-service：告警与操作审计写面（不含 /mag/audit/bootstrap）
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag

COPY mag-alarm-service/target/mag-alarm-service.jar /app/mag-alarm-service.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8096

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-alarm-service.jar"]
