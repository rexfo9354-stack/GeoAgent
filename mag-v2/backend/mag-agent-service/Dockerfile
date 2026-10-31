FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag
COPY mag-agent-service/target/mag-agent-service.jar /app/mag-agent-service.jar
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8088
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-agent-service.jar"]
