# MAG 门户 ↔ Dify 控制台 SSO

## 目标

- 浏览器停在 `http://127.0.0.1:8092/`
- 侧栏「Dify 控制台」→ `POST /mag/dify/sso` 换票 → 写 `access_token` / `refresh_token` / `csrf_token`
- 跳转 Dify（默认 `http://127.0.0.1:3080/apps`；编好 `NEXT_PUBLIC_BASE_PATH=/dify` 后改为 `/dify/apps`）

## 启用步骤

### 1. Dify

```powershell
cd E:\GeoAgent\Dify\docker
docker compose -f docker-compose.yaml -f docker-compose.mag-sso.yaml up -d api worker nginx
```

确认 `.env` 含：

- `INNER_API=true`
- `INNER_API_KEY=mag-dify-inner-...`（与 MAG 一致）
- Nginx 模板已含 `location /inner/api`

自检换票：

```powershell
curl -s -X POST http://127.0.0.1:3080/inner/api/mag/session `
  -H "X-Inner-Api-Key: $env:INNER_API_KEY" `
  -H "Content-Type: application/json" `
  -d '{"mag_user_id":"1","mag_tenant_id":"1","email":"mag-1@mag.local","name":"admin","tenant_name":"default","role":"owner"}'
```

期望 `result=success` 且含 `tokens`。

### 2. MAG

`script/docker/.env`：

```
MAG_DIFY_SSO_ENABLED=true
MAG_DIFY_SSO_BASE_URL=http://host.docker.internal:3080
MAG_DIFY_INNER_KEY=<同 INNER_API_KEY>
MAG_DIFY_REDIRECT_URL=http://127.0.0.1:3080/apps
```

重建/重启：

```powershell
# mag-server（含 Flyway V6 mag_dify_link）
# mag-front（nginx 含 /dify /console/api 反代）
```

### 3. 同域 /dify（可选）

官方 `dify-web` 镜像未带 `basePath=/dify` 时，打开 `/dify/` 可能资源路径错乱。需要：

```dockerfile
ARG NEXT_PUBLIC_BASE_PATH=/dify
```

重建 web 后设 `MAG_DIFY_REDIRECT_URL=/dify/apps`。在此之前 SSO 跳 `:3080`（Cookie 域同为 `127.0.0.1`，仍免二次登录）。

## 角色映射

| MAG | Dify |
|-----|------|
| 超管 / admin | owner（工作区首个创建者为 owner） |
| 规划/编辑 | editor |
| 知识 | dataset_operator |
| 其他 | normal |

GIS/任务/数据范围权限仍只在 MAG。

## 租户切换

门户切换租户时调用 `/mag/dify/logout` 清 Cookie；再次打开 Dify 会按新 `tenantId` 换票。
