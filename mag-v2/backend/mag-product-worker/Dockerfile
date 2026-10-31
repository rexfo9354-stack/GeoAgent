# mag-product-worker：产品算法 Worker（阶段1 #5）
# 构建（在 mag-v2/backend 执行，先 package mag-product-worker）:
#   docker build -f mag-product-worker/Dockerfile -t mag-stack/mag-product-worker:local .
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag

COPY mag-product-worker/target/mag-product-worker.jar /app/mag-product-worker.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8085

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-product-worker.jar"]
