# 自建 RAG 接入智能体：方案设计

> 状态：草案 · 范围：mag-knowledge-service（自建 RAG）与 mag-module-agent / mag-agent-service（智能体）
> 目标：让智能体的知识问答由自建 RAG 提供，替换当前线上默认的 Dify 知识源；保留 Dify 作为可回退的备选。

---

## 1. 现状

### 1.1 两条智能体链路

| 链路 | 模块 | 知识检索入口 | 当前线上状态 |
|---|---|---|---|
| A. 对话编排（规则 / intent-JSON） | `mag-module-agent` · `MagAgentChatService` | `MagKnowledgeProvider`（`dify` / `http` / `none` 三选一） | `MAG_AGENT_KNOWLEDGE_PROVIDER=dify`，即走 Dify |
| B. LangChain4j 应用（AiServices） | `mag-agent-service` · `MagAppAssemblyService` + `KnowledgeTools` | `MagKnowledgeClient` 直接调 `/knowledge/v1/search` | `MAG_AGENT_AI_ENABLED=true`，仅当应用配置挂载了知识工具时生效 |

### 1.2 已有但未打通的部分

- **`MagHttpKnowledgeProvider`（链路 A）已实现**：调用 `mag-knowledge-service` 的 `/knowledge/v1/search`，返回 `snippet` 和 `citations`。配置 `mag.agent.knowledge.provider=http` 即可启用，但线上未切换。
- **`MagKnowledgeClient`（链路 B）与 `MagHttpKnowledgeProvider` 重复实现了同一个调用**，但有三处不一致：
  - 租户：`MagKnowledgeClient` 默认 `tenantId=1`，没有会话租户。
  - 检索模式：两者都没传 `mode`，服务端取默认值 `dense`，混合检索无法用上。
  - 引用：`MagKnowledgeClient` 不返回 citations。
- **自建 RAG 的检索能力已具备**：dense（pgvector HNSW）+ sparse（pg_trgm）+ RRF 融合，`mode` 参数可选。但线上默认 `dense`，且没有重排。
- **页码不可用**：入库时 `page` 固定为 null，引用无法定位到页。

### 1.3 Dify 现状（用于对照）

- 线上知识内容在 Dify 中维护，智能体通过 Dify API 检索。
- Dify 侧未开启重排（`reranking_enable: False`），检索参数为 `top_k: 4`。

---

## 2. 目标与非目标

**目标**

1. 智能体的知识检索由自建 RAG 提供，支持混合检索（默认）。
2. 两条智能体链路共用一个检索适配层，消除重复实现。
3. 回答附带可追溯引用（文档、章节、页码），并在 `MagAgentRun` 中留痕。
4. 切换可灰度、可回退：通过配置切换，并支持影子对比期。
5. 检索质量有可量化的评测依据，再决定默认模式与是否开启重排。

**非目标（本期不做）**

- 不改造 Dify 本身，也不迁移其内部数据结构。
- 不做文档级 ACL（当前按租户隔离即可）。
- 重排与查询改写放到第二期（见第 8 节），本期只保证接入链路正确。
- 不改动多智能体编排（那是另一个议题）。

---

## 3. 目标架构

```
用户提问
  │
  ▼
智能体编排（mag-module-agent / mag-agent-service）
  │  KnowledgeRetriever（统一接口，见 4.1）
  ▼
KnowledgeRetrieverImpl ──HTTP(X-Mag-Knowledge-Key)──▶ mag-knowledge-service
  │                                                     /knowledge/v1/search
  │                                                     ├─ 嵌入查询（同一 embedding 模型）
  │                                                     ├─ dense  (pgvector HNSW)
  │                                                     ├─ sparse (pg_trgm GIN)
  │                                                     ├─ RRF 融合（当前）
  │                                                     └─ 重排（第二期）
  ▼
上下文组装（编号来源 [1][2]…，按 token 预算截断）
  ▼
LLM 生成回答 + citations → MagAgentRun 留痕 → 返回前端
```

智能体只依赖 `KnowledgeRetriever` 接口，后端可以在 `dify` / `self` / `none` 之间切换。

---

## 4. 接口与契约

### 4.1 智能体侧统一接口

新增 `KnowledgeRetriever`（放在 `mag-module-agent` 的 `knowledge` 包，两条链路共用，`mag-agent-service` 引用同一模块或复制其契约）：

```java
public interface KnowledgeRetriever {
    /** provider 名称：self / dify / none */
    String name();
    KnowledgeResult retrieve(KnowledgeQuery query);
}

public record KnowledgeQuery(
    String question,
    long tenantId,        // 必须来自会话，禁止使用硬编码默认值
    String runId,
    int topK,
    String mode,          // dense / sparse / hybrid，缺省取配置
    Map<String, Object> filters  // 预留：docType、docIds、tags
) {}

public record KnowledgeResult(
    String status,        // OK / SKIPPED / FAILED / NO_HIT
    String note,
    String snippet,       // 已按预算截断的上下文文本（带编号）
    List<Citation> citations,
    int latencyMs
) {}

public record Citation(
    long documentId, long chunkId, String title, String source,
    Integer page, String section, double score, String matchedBy
) {}
```

`MagKnowledgeProvider` 保留为 `KnowledgeRetriever` 的旧接口，过渡期内由适配器实现，待两条链路都切换后删除。

### 4.2 服务端检索接口（扩展现有 `/knowledge/v1/search`）

请求（向后兼容，新增字段均可缺省）：

```json
{
  "tenantId": 1,
  "query": "GNSS 拒止时如何切换融合模式",
  "topK": 5,
  "mode": "hybrid",
  "filters": { "docType": ["md", "pdf"], "docIds": [] },
  "rerank": false
}
```

响应（`hits` 字段新增 `chunkId`、`section`，`page` 由入库写入）：

```json
{
  "status": "OK",
  "data": {
    "mode": "hybrid",
    "tookMs": 182,
    "hits": [
      {
        "documentId": 12, "chunkId": 980, "title": "GNSS 拒止操作手册",
        "source": "ops/gnss.md", "page": 3, "section": "3.2 融合模式切换",
        "content": "……", "score": 0.0331, "matchedBy": "BOTH"
      }
    ]
  }
}
```

说明：`score` 在混合模式下是 RRF 分数，只用于排序，不同模式之间不可比较。阈值判断放在第 6 节处理。

### 4.3 鉴权与租户

- 服务间鉴权沿用 `X-Mag-Knowledge-Key`（fail-closed）。
- **风险**：当前租户由调用方在请求体里传入，持有服务密钥的一方可以指定任意租户。
- **本期措施**：智能体侧租户只从会话上下文取值，不接受外部传入；记录调用日志（租户、runId、来源）。
- **二期措施**：mag-server 为每次请求签发短期租户令牌（HMAC，含 tenantId、过期时间），knowledge-service 校验后才使用租户。

---

## 5. 入库侧要补的内容

| 项 | 现状 | 本期要求 |
|---|---|---|
| 页码 | 入库写 null | PDF 解析时按页记录；无法得知页码时保持 null |
| 章节 | 无 | 按 Markdown 标题或 Tika 结构记录"章节路径"，写入 `section` 字段 |
| 文档状态 | 异步入库，有 `kb_ingest_task` 表 | 智能体只检索 `READY` 状态的文档，`PENDING/FAILED` 不参与 |
| 嵌入模型变更 | 有 `reembed` 接口 | 切换模型前必须整库重嵌入，上线前核对 `embedding_model` 字段 |

切分参数（500 字符 / 80 重叠）本期不改，待评测后再调。

**Dify 知识内容迁移**：Dify 中的知识文档需要重新导入自建 RAG（建议通过 Dify API 导出原文，或用现有上传接口重传）。迁移完成前，智能体继续走 Dify。

---

## 6. 上下文组装与回答约束

1. **取数**：默认 `hybrid`，`topK=5`，候选数 `candidateK=20`（沿用现有配置）。
2. **过滤**：去掉 `content` 为空的命中；按 `documentId` 去重，同一文档的相邻块合并为一段，避免重复。
3. **预算**：上下文总长度上限 3000 字符（可配置）。超出时按排名从后往前裁剪，保证首条不被截断。
4. **编号**：每段前缀 `[1]`、`[2]`……，系统提示要求模型只能依据这些来源作答，并在句末标注 `[n]`。
5. **无命中**：`hits` 为空，或最高分低于阈值时，返回 `NO_HIT`。
   - 混合模式下 RRF 分数范围较小，阈值不能直接用绝对分数。本期规则：**只要有命中就使用**，由模型结合上下文判断；阈值在评测后再引入。
6. **引用返回**：`citations` 随 `MagAgentRun` 返回前端，`messages` 中的 `source` 字段沿用现有格式（`knowledge`）。

系统提示增加一条约束（示例）：

> 回答中涉及平台知识的内容，必须依据【参考资料】作答，并用 [n] 标注来源；资料中没有的内容，明确说明"知识库中未找到相关信息"，不要编造。

---

## 7. 失败降级、切换与观测

### 7.1 降级

| 情况 | 行为 |
|---|---|
| 连接超时（3 秒）或读超时（10 秒） | 返回 `FAILED`，回答不带知识，并在 `dify.note` 中注明 |
| 服务端 5xx | 同上，同时记录告警 |
| 连续失败（60 秒内 ≥5 次） | 熔断 60 秒，期间直接返回 `SKIPPED`，避免拖慢对话 |
| 鉴权失败（401/503） | 视为配置错误，写告警，不熔断 |

### 7.2 切换方案（灰度）

分三步，每步可单独回退：

1. **影子模式（1 周）**：`provider=dify` 不变，同时异步调用 self 检索并记录结果，不影响回答。对比两边的命中文档与耗时。
2. **灰度（1 周）**：按租户或按应用切换到 `self`，其它保持 Dify。
3. **全量**：`MAG_AGENT_KNOWLEDGE_PROVIDER=self`，Dify 保留为备选直至稳定。

回退方式：修改环境变量并重启 `mag-module-agent` / `mag-agent-service`，无需改代码。

### 7.3 观测

`MagAgentRun` 新增字段（需要 Flyway 迁移）：

- `knowledgeProvider`：实际使用的 provider
- `knowledgeMode`：dense / sparse / hybrid
- `knowledgeHits`：命中数
- `knowledgeMs`：检索耗时

仪表盘指标：检索成功率、P50 / P95 耗时、无命中率、引用文档 Top 10。

---

## 8. 评测与第二期

### 8.1 评测（上线前）

- 使用现有 `eval` 表和"检索评测"页面，建立 100–150 条黄金问答集（覆盖设备、任务、GNSS、禁飞等业务，每条标注期望文档）。
- 对比 `dense`、`sparse`、`hybrid` 三种模式的 **Recall@5、MRR、nDCG@5**。
- 端到端抽样 50 条，人工检查回答是否忠实于引用（faithfulness）。
- **通过标准**：`hybrid` 的 Recall@5 不低于 `dense`，且 P95 端到端延迟不超过 3 秒（不含 LLM 生成）。

### 8.2 第二期（需单独立项）

| 项 | 说明 | 决策点 |
|---|---|---|
| 重排 | 对 top-20 重排，输出 top-5 | 方案 A：独立重排服务（如 bge-reranker，部署在 Docker 中）；方案 B：用现有 LLM 打分（延迟高，但不增加服务） |
| 查询改写 | 对口语化问题做改写或多查询 | 视评测结果决定 |
| 租户令牌 | 4.3 节的二期措施 | — |
| 文档 ACL | 按角色限制可见文档 | 视业务需求 |

---

## 9. 实施计划

| 阶段 | 内容 | 产出 |
|---|---|---|
| P0 统一接口 | 新增 `KnowledgeRetriever`，`MagHttpKnowledgeProvider` 与 `MagKnowledgeClient` 合并为一个实现；工具路径改用统一接口；检索请求显式传 `mode` 与会话租户 | 代码改动 + 单元测试 |
| P1 引用与上下文 | 入库写入 `section`、`page`；上下文组装与编号；系统提示更新；`MagAgentRun` 字段迁移 | 回答带 [n] 引用 |
| P2 影子评测 | 影子模式运行，收集两边结果；建立黄金集；完成三模式评测 | 评测报告 |
| P3 灰度切换 | 按租户切换；观察指标；全量切换 | 切换记录与回退预案 |
| P4 第二期 | 重排、租户令牌（按第 8 节决策） | — |

---

## 10. 风险与待决策

| 风险 | 影响 | 应对 |
|---|---|---|
| 嵌入模型依赖宿主机 Ollama（`host.docker.internal`） | 宿主机不可用则入库和检索都失败 | 经模型网关转发并设置健康检查；失败时智能体降级为无知识回答 |
| 租户由调用方传入 | 服务密钥泄露可跨租户读取 | 本期只从会话取租户并记日志；二期签发租户令牌 |
| Dify 与自建知识内容不一致 | 切换后回答口径变化 | 影子期对比；迁移时保留文档来源字段 |
| 延迟增加 | 对话变慢 | 设定 P95 预算；超时降级；熔断 |
| 中文三元组检索对短词不敏感 | 关键词类问题召回弱 | 评测中单独统计短查询；必要时增加词典或改用全文检索 |

**需要你决定的事项**

1. 线上主力切换到自建 RAG 的时间窗口，以及灰度的租户范围。
2. 重排采用方案 A（独立服务）还是方案 B（LLM 打分）。
3. Dify 知识文档的迁移方式（API 导出，还是人工重传）。
4. 是否同时改造 `mag-agent-service` 的 AiServices 链路，还是只改 `mag-module-agent`。

---

## 附：涉及的主要文件

- 智能体：`mag-module-agent/.../agent/knowledge/`（`MagKnowledgeProvider`、`MagHttpKnowledgeProvider`、`MagKnowledgeResult`）、`service/MagAgentChatService.java`
- 智能体（LangChain4j）：`mag-agent-service/.../client/MagKnowledgeClient.java`、`tools/KnowledgeTools.java`、`orchestration/MagAppAssemblyService.java`
- 自建 RAG：`mag-knowledge-service/.../service/MagHybridSearchService.java`、`service/MagKnowledgeAsyncService.java`、`rag/MagChunker.java`、`rag/MagVectorStore.java`、`web/MagKnowledgeController.java`
- 配置：`mag-module-agent` 的 `mag.agent.knowledge.*`；`script/docker/.env` 中 `MAG_AGENT_KNOWLEDGE_PROVIDER`
