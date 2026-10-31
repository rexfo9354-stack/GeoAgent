# mag-device-service：设备写面（/mag/device 不含 bootstrap、/mag/group、/mag/gw、/mag/cert）
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag

COPY mag-device-service/target/mag-device-service.jar /app/mag-device-service.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8093

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-device-service.jar"]
