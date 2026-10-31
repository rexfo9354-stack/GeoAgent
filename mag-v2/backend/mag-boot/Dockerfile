# mag-server 生产镜像：JRE 21 + 预打包 Spring Boot 瘦身/普通 jar。
# 构建（在 mag-v2/backend 执行，先跑 scripts/build_mag_backend.ps1 产 jar）:
#   docker build -f mag-boot/Dockerfile -t mag-stack/mag-server:local .
# compose 已切到 build:（context=backend），不再依赖宿主 bind mount。
FROM eclipse-temurin:21-jre
WORKDIR /app

# 非 root 运行（镜像内创建用户），日志/上传目录预建并授权
RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs /app/uploads && chown -R mag:mag /app
USER mag

COPY mag-boot/target/mag-server.jar /app/mag-server.jar

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8083

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-server.jar"]
