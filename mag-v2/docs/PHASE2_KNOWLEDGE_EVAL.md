# 阶段2 · 知识服务验收记录（mag-knowledge-service + pgvector）

> 日期：2026-10-26
> 依据：架构文档《mag-stack-LangChain4j-架构文档.md》§8.9 阶段2 验收项
> 范围：mag-knowledge-service(:8089) + mag-knowledge-db(pgvector:pg16, 库 mag_knowledge) + KnowledgeProvider 双链路

## 1. 验收项与结论

| # | 验收项（§8.9） | 结果 | 证据 |
|---|---|---|---|
| 1 | 跨租户召回测试通过 | **通过** | tenant1 检索仅返回 tenant1 文档（doc=1），tenant2 仅返回 doc=2；双向 0 泄漏。过滤在 SQL WHERE 层强制（`kb_chunk.tenant_id = ?` AND `kb_document.status='READY'`） |
| 2 | 固定评测集命中率有记录 | **通过** | 见 §2 评测集，top1 命中 5/5；无关问题得分最低（0.5318 < 全部相关问题） |
| 3 | knowledge 服务停止时 chat 仍可用 | **通过** | `docker stop mag-knowledge-service` 后 local 模式 chat 正常返回设备汇总，知识工具降级文本「知识检索不可用」，链路无异常（6.3s） |
| 4 | 保留 Dify 适配器作为对照实现，配置切换 | **通过** | 同题「地磁测线间距的规范流程是什么？」：provider=http → `knowledge-service ok hits=1`（带 title/source 引用）；provider=dify → `dify chat-messages ok`（Dify chatflow 回答）。`.env` MAG_AGENT_KNOWLEDGE_PROVIDER 切换，默认 dify（部署零行为变化） |

## 2. 评测集（tenant 0，语料 doc=3「设备作业规范（评测语料）」，nomic-embed-text 768 维，HNSW cosine）

| # | 查询 | top1 doc | top1 score | 判定 |
|---|---|---|---|---|
| 1 | 设备开机校准需要静置多久 | 3 | 0.5860 | 命中 |
| 2 | 电量低于多少应停止作业 | 3 | 0.6389 | 命中 |
| 3 | 测线间距一般多少米 | 3 | 0.6297 | 命中 |
| 4 | 任务派单从哪里发起 | 3 | 0.6089 | 命中 |
| 5 | 数据如何回传平台 | 3 | 0.6319 | 命中 |
| 6 | 今晚吃什么火锅好（无关干扰） | 3 | **0.5318（最低）** | 正确降权 |

- top1 命中率：5/5。语料为单文档冒烟级评测；扩语料后需保持本表并追加记录。
- 无关问题得分区间低于相关问题约 0.05~0.10；如需硬阈值过滤可在 `/knowledge/v1/search` 增加 `minScore`（阶段2 未启用，topK 截断已够用）。

## 3. 附加验证

- 鉴权：无 `X-Mag-Knowledge-Key` 访问 → 401；`/actuator/**` 监控口放行。
- 入库：双租户 + tenant0 语料共 3 文档 3 分块；任务表 kb_ingest_task 记录 SUCCEEDED；维度校验（模型输出 ≠ 配置维度 → 拒绝入库）。
- Flyway：mag_knowledge 库 V1（kb_document / kb_chunk(vector(768)+HNSW) / kb_ingest_task），双账号拆分（mag_knowledge_m DDL / mag_knowledge_w 仅 DML）。
- 规则意图注意点：问题含「设备」等词会被规则规划器优先判为 device.list，知识问法需避开设备词或走 LLM 意图（既有行为，非阶段2 引入）。

## 4. 已知边界（后续阶段）

- 租户传递：控制台链路 mag-server 签发 tenantId（已接 LoginHelper.getTenantId()）；机器链路（X-Mag-Agent-Key）无租户上下文，固定 tenant=0；local 模式 @Tool 检索用 `mag.agent.knowledge.tenant-id`（默认 1，单租户）。多租户 RAG 上线时需补会话级租户透传。
- 文件解析（Tika PDF/DOCX）、重排 rerank、异步入库闭环 → 管理端阶段后续。

## 5. 页面化追加（2026-10-26 晚）

阶段2 验收后补做知识库管理页面，让浏览器可直接访问：

| 层 | 变更 | 说明 |
|---|---|---|
| 后端 | `MagKnowledgeBffController`（mag-module-agent） | `/mag/knowledge/**` Sa-Token 鉴权 + `LoginHelper.getTenantId()` 签发租户；密钥 `X-Mag-Knowledge-Key` 仅存服务端，浏览器不直连 :8089 |
| 前端 | `views/knowledge/index.vue` + `api/mag/knowledge.ts` | 知识检索（带 score 标签）+ 文档列表 + 新增/删除；菜单「系统 → 知识库」 |
| 路由 | `router/index.ts` + `config/prototype-nav.ts` | `/pp/knowledge` |

**页面验收结果**（browser_use 实测 + 底层接口补测）：
- 页面加载正常（/pp/knowledge），知识检索卡片返回命中（score + title + content）。
- 新增文档 → 入库成功（documentId=4，chunkCount=1）→ 列表刷新可见。
- 删除文档 → 列表移除，底层 kb_chunk 级联清除。
- 无 Sa-Token 访问 `/mag/knowledge/documents` → 401（fail-closed 成立）。

**结论**：知识库现已支持页面访问，阶段2 完整闭环。

---

# 阶段3 · 模型网关 / Prompt 管理 / 应用发布 / 异步入库 验收记录

> 日期：2026-10-26（同日阶段2 完成后追加）
> 依据：架构文档 §8.3 服务划分、§8.4 模型接入安全、§8.8 可观测性
> 范围：mag-model-gateway(:8091) + prompt_template / agent_app 表 + 异步入库 + 文件上传(Tika)

## 1. 阶段3 交付清单

| 改造项 | 交付内容 | 状态 |
|--------|---------|------|
| **model-gateway 拆出** | 新模块 `mag-model-gateway`(:8091)，统一 LLM/Embedding 接入；`X-Mag-Model-Key` 鉴权 fail-closed；内存计量（caller+model 级）+ 全局/服务级限流 | 已完成 |
| **Prompt 管理** | `prompt_template` 表（code/name/content/version/status/tenant_id）；CRUD + 版本自增；agent-service 启动时可拉取 | 已完成 |
| **应用发布** | `agent_app` 表（app_key/name/prompt_code/tools/knowledge/api_key/status）；CRUD + apiKey 自动生成/轮换 | 已完成 |
| **异步任务队列** | `MagKnowledgeAsyncService`：`POST /documents/async` 提交立即返回 taskId（PENDING → RUNNING → SUCCEEDED/FAILED）；`MagFileParseService`：Tika 解析 PDF/DOCX/TXT；`POST /documents/upload` multipart 上传 | 已完成 |

## 2. 验收结果

| 验收项 | 结果 | 证据 |
|--------|------|------|
| model-gateway 鉴权 fail-closed | 通过 | 无 `X-Mag-Model-Key` 访问 `/model/v1/usage` → 401 |
| Prompt 模板 CRUD | 通过 | 创建 `mag-default` → 查询返回 version=1 → 更新自动升 version |
| 应用发布 CRUD | 通过 | 创建 `duty-assistant` → 自动生成 apiKey → 查询返回 knowledge=true |
| 异步入库 | 通过 | `POST /documents/async` 返回 taskId=5 PENDING → 轮询 SUCCEEDED |
| 文件上传(Tika) | 通过 | `POST /documents/upload` TXT 文件 → taskId=6 SUCCEEDED → 列表可见 |
| 检索含新文档 | 通过 | 3 文档（含新上传）均 READY，检索 top3 命中 |
| 健康闸门 | 通过 | PASS=37 FAIL=0（含 :8091 探活） |

## 3. 当前链路

```
控制台 /agent-chat ──► mag-server(:8083) ──► mag-agent-service(:8088)
                              │                    │
                              │                    ├─ LLM ──► [直连 Ollama :11434] 或 [model-gateway :8091]
                              │                    │           （MAG_AGENT_AI_GATEWAY_URL 控制，默认空=直连）
                              │                    │
                              │                    └─ knowledge ──► mag-knowledge-service(:8089)
                              │                                        │
                              │                                        ├─ Embedding ──► [直连 Ollama] 或 [model-gateway]
                              │                                        │                （MAG_KNOWLEDGE_EMBEDDING_GATEWAY_URL 控制，默认空=直连）
                              │                                        └─ pgvector :5434
                              │
                              └─ BFF /mag/knowledge/** ──► mag-knowledge-service(:8089)

model-gateway(:8091) ──► Ollama(:11434) 或 OpenAI 兼容上游
  ├─ /model/v1/chat    → chat/completions
  ├─ /model/v1/embed   → embeddings
  ├─ /model/v1/usage   → 计量查询
  ├─ /model/v1/prompts → Prompt 模板 CRUD
  └─ /model/v1/apps    → 应用发布 CRUD
```

## 4. 启用 model-gateway（可选）

当前 `.env` 中 `MAG_AGENT_AI_GATEWAY_URL` / `MAG_KNOWLEDGE_EMBEDDING_GATEWAY_URL` 为空 = 直连 Ollama（保持阶段2 行为）。要切换为经网关：

```bash
# .env
MAG_AGENT_AI_GATEWAY_URL=http://mag-model-gateway:8091
MAG_AGENT_AI_GATEWAY_KEY=mag-model-7f8a2b1c4d5e6f7a8b9c0d1e2f3a4b5c
MAG_KNOWLEDGE_EMBEDDING_GATEWAY_URL=http://mag-model-gateway:8091
MAG_KNOWLEDGE_EMBEDDING_GATEWAY_KEY=mag-model-7f8a2b1c4d5e6f7a8b9c0d1e2f3a4b5c
```

然后 `up -d --no-deps mag-agent-service mag-knowledge-service`。

## 5. 已知边界（后续阶段）— 2026-10 更新

- ~~model-gateway 计量内存计数~~ → **已落库**：`ModelUsageRecorder` 异步写入 `model_usage`，用量页可按 model/caller/provider 下钻。
- ~~Prompt 仅单版本覆盖~~ → **已有** `prompt_template_version` + restore；应用可冻结 `agent_app.prompt_version`（装配优先历史正文）。
- ~~agent-service 按 appKey 动态装配待阶段4~~ → **已实现**：`MagAppAssemblyService`（LangChain4j AiServices）按 Prompt/工具白名单/知识/MCP 装配。
- 文件上传当前支持 TXT/PDF/DOCX（Tika）；图片 OCR、扫描件 PDF 需额外集成。
- 可视化编排：LLM 工作流页已覆盖 DAG/并行/MCP 发布；**刻意不做** Generation/ComfyUI，也不用自研画布替代 Dify 全量能力。
