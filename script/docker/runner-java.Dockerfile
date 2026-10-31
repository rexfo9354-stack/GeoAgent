# CI backend job 容器镜像：Maven/JDK21 + Node20 + git + python3
# 背景：actions/checkout@v4 是 JS action，需要 node 运行时；官方 maven 镜像无 node。
# 构建（仓库根执行）：
#   docker build -f script/docker/runner-java.Dockerfile -t mag-stack/runner-java:local .
# compose 的 GITEA_RUNNER_LABELS 已把 java 标签映射到本镜像。
FROM maven:3.9-eclipse-temurin-21

ARG NODE_VERSION=v20.18.1

RUN apt-get update \
 && apt-get install -y --no-install-recommends git curl xz-utils ca-certificates python3 \
 && curl -fsSL "https://nodejs.org/dist/${NODE_VERSION}/node-${NODE_VERSION}-linux-x64.tar.xz" -o /tmp/node.tar.xz \
 && tar -xJf /tmp/node.tar.xz -C /usr/local --strip-components=1 \
 && rm -f /tmp/node.tar.xz \
 && apt-get clean && rm -rf /var/lib/apt/lists/*

# python3 供对账闸门脚本（api_inventory_scan.py / golden_drift_sync.py）使用；
# maven:3.9-eclipse-temurin-21 精简镜像并不自带 python3，必须在上面 apt 显式安装。
