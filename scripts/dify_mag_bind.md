# MAG ↔ Dify 绑定说明

## 1. 启动 Dify

```powershell
cd E:\GeoAgent\Dify\docker
# .env 已设 EXPOSE_NGINX_PORT=3080、VECTOR_STORE=pgvector
docker compose up -d
```

控制台：http://127.0.0.1:3080  

## 2. 初始化与 API Key

1. 浏览器打开控制台，完成管理员初始化。  
2. 创建 **Chatbot / Chatflow** 应用（可挂知识库）。  
3. 应用 → API 访问 → 复制 **API Key**（`app-...`）。  
4. 写入 mag-stack：

```env
MAG_AGENT_DIFY_ENABLED=true
MAG_AGENT_DIFY_BASE_URL=http://host.docker.internal:3080/v1
MAG_AGENT_DIFY_API_KEY=app-xxxxxxxx
```

5. 重建 mag-server：

```powershell
cd E:\GeoAgent\mag-stack\script\docker
docker compose -f docker-compose.mag-stack.yml --env-file .env up -d --force-recreate mag-server
```

## 3. 身份贯通（本阶段）

- 调用 Dify 时 `user` = `mag:{tenantId}:{userId}:{runId}`（服务端生成）。  
- 浏览器不持有 Dify Key。  
- 租户级应用映射表（多租户多 Key）留后续；当前为**全站一个 App Key**。

## 4. 冒烟

登录 MAG → `/pp/agent-chat` 提问 → 审计里 `difyStatus=OK` 且答案含 Dify 摘要。
