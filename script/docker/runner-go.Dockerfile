# CI go job 容器镜像：Go 1.25 + git + Node20
# 背景（同 runner-java.Dockerfile）：actions/checkout@v4 是 JS action，需要容器内含 node 运行时。
# 官方 golang 镜像无 node，必须显式安装；git 已在 golang:1.25(bookworm) 内置。
# 构建（上下文用 script/docker：仓库根上下文 1.3GB（含 mag-v2/web/node_modules，
# 且无 .dockerignore），传输时间远超镜像构建本身）：
#   docker build -f script/docker/runner-go.Dockerfile -t mag-stack/runner-go:local script/docker
FROM golang:1.25

ARG NODE_VERSION=v20.18.1

# 用 .tar.gz 而非 .tar.xz：golang:1.25(bookworm) 未装 xz，tar -xJ 会以 status 2 失败
RUN curl -fsSL "https://nodejs.org/dist/${NODE_VERSION}/node-${NODE_VERSION}-linux-x64.tar.gz" -o /tmp/node.tar.gz \
 && tar -xzf /tmp/node.tar.gz -C /usr/local --strip-components=1 \
 && rm -f /tmp/node.tar.gz \
 && node -v && git --version

# 国内模块代理：proxy.golang.org / sum.golang.org 在本环境不可达（已验证 goproxy.cn 可用）
ENV GOPROXY=https://goproxy.cn,direct \
    GOSUMDB=sum.golang.google.cn
