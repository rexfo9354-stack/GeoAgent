FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 1001 --create-home mag && mkdir -p /app/logs && chown -R mag:mag /app
USER mag
COPY mag-knowledge-service/target/mag-knowledge-service.jar /app/mag-knowledge-service.jar
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8089
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/mag-knowledge-service.jar"]
