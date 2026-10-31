# mag-product-service：产品在线 API（引导页留在 mag-server，工人仍是 mag-product-worker）
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag

COPY mag-product-service/target/mag-product-service.jar /app/mag-product-service.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8097

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-product-service.jar"]
