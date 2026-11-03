# OTel Java Agent 放置目录（容器内挂载为 /otel:ro）

本目录被 `docker-compose.mag-stack.yml` 以 `./otel:/otel:ro` 挂载到 **13 个 Java 服务**，
用于无侵入接入 OpenTelemetry。目录默认只有本说明文件，**不提交 jar**（见 .gitignore 建议）。

## 1. 在线环境

```bash
cd script/docker/otel
curl -fL -o opentelemetry-javaagent.jar \
  https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v2.9.0/opentelemetry-javaagent.jar
```

## 2. 离线交付（与 export_bundle 配套）

在联网机下载同版本 jar，随交付包放到 `script/docker/otel/opentelemetry-javaagent.jar`；
`export_bundle.ps1` 打出的产物中该文件需与镜像 tar 同级保存。

## 3. 启用

`script/docker/.env` 增加：

```dotenv
MAG_OTEL_JAVA_OPTS=-javaagent:/otel/opentelemetry-javaagent.jar
MAG_OTEL_EXPORTER_ENDPOINT=http://mag-otel-collector:4317
MAG_ENV=single-host
```

然后 `docker compose -f script/docker/docker-compose.mag-stack.yml up -d`（Java 服务需重建容器，不需要重打镜像）。

**默认 `MAG_OTEL_JAVA_OPTS` 为空**：宁可追踪缺失，也不让缺 jar 的单机在启动阶段被 JVM 拖死。
未启用时服务行为与之前完全一致（`JAVA_TOOL_OPTIONS` 为空字符串）。

## 4. 验证

```bash
# collector 是否收到数据
docker logs mag-otel-collector --tail 20
# tempo 是否有 block / 可查
curl -s http://127.0.0.1:13200/ready
# Grafana: Explore → Tempo → Search，service.name 应出现 mag-server / mag-mission-service 等
```

## 5. 采样与成本

单机默认按 javaagent 的 `parentbased_ratio` 采样；高流量环境建议在 `.env` 覆盖：

```dotenv
MAG_OTEL_JAVA_OPTS=-javaagent:/otel/opentelemetry-javaagent.jar -Dotel.traces.sampler=parentbased_traceidratio -Dotel.traces.sampler.arg=0.2
```
