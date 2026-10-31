# mag-spatial-service：空间写面（不含字典同步与 /mag/infra）
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag

COPY mag-spatial-service/target/mag-spatial-service.jar /app/mag-spatial-service.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8094

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-spatial-service.jar"]
