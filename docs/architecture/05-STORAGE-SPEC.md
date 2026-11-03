# 对象存储接入规范（MinIO）

> 版本：V1.0（2026-11-03）· 对应服务：`mag-minio`（API 19000 / 控制台 19002）、`mag-minio-init`（一次性建桶）
> 原则：**库只存元数据与对象键，大文件一律入桶**；禁止把二进制塞进 MySQL。

---

## 1. 桶划分

| 桶 | 内容 | 写入方 | 读取方 | 生命周期 |
|---|---|---|---|---|
| `mag-raw` | 原始地磁/GNSS 数据文件、设备上传原件 | gateway / stream-service | product-worker、运维导出 | 永久（按租户归档） |
| `mag-products` | 产品成果：GeoTIFF、DEM、栅格、GLB/GLTF、3D Tiles | product-worker | 前端（签名 URL）、GeoServer（如需） | 永久；`tmp/` 前缀 365 天过期 |
| `mag-documents` | 知识库原文（PDF/DOCX/MD） | knowledge-service | 检索链路、下载 | 随文档生命周期（删除文档即删对象） |
| `mag-attachments` | 平台附件：航点照片、任务附件、导入模板回执 | 各业务服务 | 前端 | 默认永久，可按业务加规则 |

> 全部桶为**私有**（`mc anonymous set none`），不做匿名读；对外一律签名 URL。

---

## 2. 对象键规范

```
{tenantId}/{domain}/{yyyy}/{MM}/{businessId}/{uuid}.{ext}
```

示例：

```
1001/raw/2026/11/DEV-8f3a/2b0c1f7e.tiff
1001/products/2026/11/PJOB-2231/9a1e...grd
0/documents/kb/2026/11/DOC-778/3f7c....pdf
1001/attachments/2026/11/MISSION-556/航点1.jpg
```

规则：

1. **首段必须是 `tenantId`**（系统级用 `0`），便于按租户前缀做批量授权与清理。
2. `uuid` 为对象唯一名，**不用原文件名做键**（避免覆盖、路径注入、中文编码问题）。
3. 原文件名、`sha256`、大小、MIME 全部写**元数据表**，不依赖对象名表达语义。
4. 分片上传的临时对象放 `tmp/` 前缀，合并完成后搬移，避免污染正式前缀。

---

## 3. 数据库侧必须记录的字段

任何引用对象的表统一包含：

| 字段 | 说明 |
|---|---|
| `object_key` | 桶内完整键（不含桶名） |
| `bucket` | 桶名（跨桶复用时需要） |
| `file_name` | 原始文件名（展示用） |
| `content_type` | MIME |
| `size_bytes` | 字节数 |
| `sha256` | 内容摘要（去重/校验） |
| `tenant_id` | 租户隔离，**必须有** |
| `version` | 对象版本（同名替换时递增） |

**反例**：把 `http://minio:9000/...` 绝对 URL 存库 —— 一旦换域名/端口全量失效。库内只存 `object_key`，URL 由服务端签名时拼。

---

## 4. 访问控制

| 场景 | 方式 |
|---|---|
| 前端下载/预览 | 服务端签发 **presigned GET URL**，TTL ≤ 10 分钟；URL 不落库、不进日志 |
| 服务间读写 | 服务用独立 access key（建议后续为每个服务建 policy：`mag-raw` 只写、`mag-products` 读写），**避免全部用 root** |
| GeoServer 读产品 | 优先同步到 PostGIS/文件挂载；确需 S3 时用只读 key |
| 运维 | 控制台仅绑 `127.0.0.1:19002`；跨机访问需 SSH 隧道 |
| 审计 | 关键下载动作写 `mag_alarm.audit`（谁、何时、哪个 `object_key`） |

当前阶段以 `MAG_MINIO_ROOT_USER/PASSWORD` 单账号起步，**生产前必须**拆出按服务的 key + policy。

---

## 5. 生命周期与容量

| 规则 | 现状 |
|---|---|
| `mag-products/tmp/` 365 天过期 | `mag-minio-init` 已添加 |
| 其它桶 | 永久保留；归档策略随"租户归档"需求再定 |
| 容量监控 | 待办：`mc admin info` 或 MinIO 自带 metrics 接 Prometheus |
| 单机风险 | 单节点无副本，磁盘损坏即丢；依赖 `export_bundle.ps1` 的卷快照与 `backup_data.ps1` |

---

## 6. 从现有存储迁移

当前事实：

| 现有位置 | 内容 | 迁移动作 |
|---|---|---|
| `mag-server-uploads` 卷 | 平台上传文件 | 扫库中引用路径 → 逐条 `mc cp` → 回填 `object_key` → 双读一段时间 |
| `device-gateway` 容器内 `data/uploads` | 设备上传分片 | 迁移到 `mag-raw`，分片合并后再入正式前缀 |
| `geoserver_data/`（宿主 bind） | 图层配置与部分数据 | **不迁移**（属 GeoServer 自身 data_dir） |

迁移脚本建议：按 `tenantId/domain/yyyy/MM` 生成键 → 计算 `sha256` → `mc cp --attr` → 更新元数据表 → 校验抽样 → 切换读取开关（配置 `MAG_STORAGE_MODE=local|s3`）。

---

## 7. 禁止事项

1. 禁止匿名可读桶、禁止 `mc anonymous set download`。
2. 禁止把 preset URL 存进数据库或写日志。
3. 禁止用原文件名直接做对象键。
4. 禁止跨租户复用 `object_key`。
5. 禁止把 >1MB 的二进制写入 MySQL（含 BLOB/长 base64）。
6. 禁止在容器启动脚本里调用 `mc admin` 修改全局策略（应由运维显式执行）。
