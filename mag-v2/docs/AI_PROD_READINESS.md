# AI 生产级达标门禁（LangChain4j / mag-v2）

> **配套**：[AI_MATURITY_SCORECARD.md](AI_MATURITY_SCORECARD.md)（L0–L4 与五维打分）  
> **轮次对齐**：P0-L3-2026-10-29  
> **目的**：把「功能基本对齐 Dify」收成可签字的生产出口准则，而不是功能堆砌清单。

---

## 1. 宣称口径（退出准则）

| 宣称 | 必须满足 |
|------|----------|
| **生产级 Agent** | Scorecard 中 P0 域 **D1 / D2 / D3 / D5 / D6** 全部 ≥ **L3**，且下文 §2 跨域门禁全部「满足」或「部分」已标注豁免 |
| **生产级编排 / 多智能体** | 在上一行基础上，**D7 / D8** ≥ **L3** |
| **运营成熟（L4）** | 全部 P0+P1 域 ≥ L3，且 §4 P2 容量/评测/演练有当季记录 |

当前 Scorecard 复评结论：**生产级 Agent + 生产级编排/多智能体 可达宣称**；发版前跑 `e2e_agent_ai.py`（对齐 §5）并确认 Prometheus `mag-ai-slo` 规则组加载。

---

## 2. 跨域生产门禁

| # | 门禁 | 达标定义 | 当前 | 证据 |
|---|------|----------|------|------|
| G1 | 默认主路径单一 | 生产默认 **LC4j `local` + 知识 `http` + 对话经 model-gateway**；Dify 仅灾备/对照 | **满足** | `.env` / compose / `mag-agent-service` yml：`MAG_AGENT_MODE=local`，`MAG_AGENT_KNOWLEDGE_PROVIDER=http`，`MAG_AGENT_AI_GATEWAY_URL` 指向网关 |
| G2 | 密钥 fail-closed | 工具/知识/模型 Key 未配则拒；密钥环境注入不进镜像层明文仓库策略另管 | **满足** | `X-Mag-Agent-Key` / `X-Mag-Knowledge-Key` / `X-Mag-Model-Key`；MCP `allowed-hosts` 空则拒绝注册 |
| G3 | 租户隔离 | 知识检索 SQL 强制 `tenant_id`；控制台 BFF 签发租户；Agent 可传 `X-Mag-Tenant-Id` | **满足** | [PHASE2_KNOWLEDGE_EVAL.md](PHASE2_KNOWLEDGE_EVAL.md)；`MagAppKnowledgeContext.tenantId` |
| G4 | 调用预算 / 配额 | 运行级工具预算；应用级小时配额可配 | **满足** | `MagAgentBudgetService`（Redis）；`agent_app.quota_per_hour` |
| G5 | 失败降级 | 知识宕机 chat 不中断；duty 汇总失败 → DEGRADED 非整 run 5xx | **满足** | PHASE2 §1.3；`DutyBriefingService` DEGRADED |
| G6 | 固定回归包 | 发版前固定用例可复跑且有记录 | **满足** | `backend/scripts/e2e_agent_ai.py` 覆盖 §5（租户隔离/chat 不串话/rotate/MCP SSRF/duty/工作流 validate/网关负例）；知识 PHASE2 仍作评测补充 |
| G7 | SLO 可观测 | chat / 知识检索 / 工具 / 工作流有 p95 或错误率告警口径 | **满足** | Micrometer `percentiles-histogram`（agent/knowledge/gateway/mag-server）；Prometheus `mag-ai-slo` 组（p95+错误率）；Grafana `mag-ai-slo` |
| G8 | 变更可回滚 | Prompt restore、应用冻结版本、Key 轮换立即生效 | **满足** | `prompt_template_version`；`AgentAppMapper.updateApiKey`；应用 `promptVersion` |

**签字规则**：G1–G8 发版前须「满足」。若临时降为「部分/不足」，须在发版说明写明补偿措施（§5 手工清单 + 值班盯盘）。

---

## 3. 分域门禁（对照 Scorecard）

### P0（挡「生产级 Agent」）

| 域 | 功能对齐最低点 | 生产级额外项 | 代码/文档锚点 | 状态 |
|----|----------------|--------------|---------------|------|
| D1 对话 | 多轮、prompt、流式 | 禁串话 memory、预算、run 留痕、经网关、**对话状态机**、**LLM/工具重试** | `MagDialogStateMachine`；`RetryingChatModel`/`MagRetryExecutor`；`resolveMemoryId`；预算；run 留痕 | L3 |
| D2 工具/FC | 平台+知识+MCP 白名单 | SSRF 白名单、调用审计、超时 | `MagMcpToolRegistry.assertUrlAllowed`；`GET /agent/v1/mcp/audit` | L3 |
| D3 知识 | hybrid/重排/管理 UI | 租户隔离、评测、降级 | [PHASE2_KNOWLEDGE_EVAL.md](PHASE2_KNOWLEDGE_EVAL.md)；`mag-knowledge-service` | L3 |
| D5 应用 | appKey 装配、预检、轮换 | 脱敏、配额、禁用即时 | `MagAppAssemblyService`；`MagAgentAppController` | L3 |
| D6 网关 | 多 Provider、计量、限流 | 熔断、主路径经网关、用量页 | `MagProviderCircuitBreaker`；`/model/v1/circuit`；`/pp/model-usage` | L3 |

### P1（挡 L4 / 运营闭环，不挡本轮 L3 宣称）

| 域 | 待关门禁 | Scorecard ID |
|----|----------|--------------|
| D4 Prompt | 细粒度权限 + who/before/after 审计 | P1-D4-1 |
| D7 编排 | cancel + agent 节点固定 **run** 冒烟（validate 已进 e2e） | P1-D7-1 |
| D8 多智能体 | HITL 待批持久化（duty 信封已进 e2e） | P1-D8-2 |
| D9 控制台 | 审计 ACTION_MAP 覆盖 AI 操作全集 | P1-D9-1 |
| 跨域 | ~~P1-X-1 / P1-X-2~~ 已关闭（见 §2 G6/G7） | — |

### P2（L3→L4）

1. 季度评测集扩语料（知识 top1 表追加）与对比报告  
2. 并发 chat / 入库峰值 / 网关限流演练记录写入 Scorecard  
3. Dify 灾备切换演练（`platform` 或知识 `dify`）一年至少一次  

---

## 4. 证据索引（评估时填写「证据」列）

| 能力 | 已有证据 | 缺失（建议补） |
|------|----------|----------------|
| 知识租户隔离 + top1 | [PHASE2_KNOWLEDGE_EVAL.md](PHASE2_KNOWLEDGE_EVAL.md)；`e2e_agent_ai.py` 跨租户 | 多文档扩语料回归脚本 |
| 知识管理 UI | PHASE2 §页面验收 | — |
| 模型网关 / Prompt / 应用 | PHASE2「阶段3」；`e2e_agent_ai.py` rotate + 坏 Key | — |
| Agent 双模式 | [PHASE0_NOTES.md](PHASE0_NOTES.md) §15；`.env` local+http；`e2e_agent_ai.py` chat/runId/dialog | — |
| 对话状态机 | `MagDialogStateMachine`（Redis）；`GET/POST /agent/v1/dialog/*`；chat 回 `dialog` | HITL 与 AWAITING_CONFIRM 联调加深 |
| Agent 环重试 | `mag.agent.retry.*`；`RetryingChatModel`；平台/知识 TOOL 退避 | 流式 LLM 连接前重试（可选） |
| MCP SSRF / 审计 | `allowed-hosts`；`e2e_agent_ai.py` 非法 host | `/agent/v1/mcp/audit` 可读性抽检 |
| Duty 降级 | `DutyBriefingService`；`e2e_agent_ai.py` 信封非未处理 5xx | 强制汇总失败负例可选 |
| 工作流 agent 节点 | Validator + `e2e_agent_ai.py` validate | 固定 **run** 冒烟进 CI |
| 平台通用 e2e | `backend/scripts/e2e_*.py`、`stack_health.ps1`、**`e2e_agent_ai.py`** | 挂 CI 可选 |
| 熔断 / 用量 / SLO | `/model/v1/circuit`；Prometheus `mag-ai-slo`；Grafana `mag-ai-slo` | 告警通知渠道（Pager/企微）按环境配 |
| 成熟度打分 | [AI_MATURITY_SCORECARD.md](AI_MATURITY_SCORECARD.md) §4 / §4b | 每季更新轮次 |

---

## 5. 发版前回归清单（G6；优先自动化）

**首选**：`python mag-v2/backend/scripts/e2e_agent_ai.py`（须 `ALL PASS`）。脚本覆盖下列项；仅当自动化不可用时才手工勾选并附结果：

1. [ ] 知识跨租户：tenant A 问句不召回 B 文档  
2. [ ] `POST /agent/v1/chat` + `appKey`：空白/`default` `X-Mag-Run-Id` 不串话  
3. [ ] 应用 rotate-key：旧 Key 失效，新 Key 可用  
4. [ ] MCP 登记非法 host：被拒  
5. [ ] `POST .../duty/briefing`：正常或 DEGRADED，业务信封非未处理 5xx  
6. [ ] 工作流 validate：含 `agent-app` / `duty-briefing` 类型  
7. [ ] 网关：错误 Key 拒绝；`/model/v1/circuit` 可达  
8. [ ] 知识错误 Key fail-closed；chat 路径不依赖知识 Key  

**G7 发版抽检**：Prometheus `/api/v1/rules` 含 `mag-ai-slo`；Grafana 面板 uid `mag-ai-slo` 可见。

---

## 6. 评估节奏

| 时机 | 动作 |
|------|------|
| 发版前 | 重跑 Scorecard §4b；勾选 §5；更新本文 §2 门禁状态 |
| 每季度 | 全量五维重打分；P2 演练记一条变更记录 |
| P0 代码合入后 | 必须新开 Scorecard 轮次，禁止只改宣称不改表 |

流程：

```text
填 Scorecard 五维 → 链证据 → 对照本文 §2/§3 门禁 → 宣称或列 P1/P2 → 发版说明引用轮次名
```

---

## 7. 与 Dify 的关系（生产默认）

| 路径 | 用途 |
|------|------|
| **主** | `MAG_AGENT_MODE=local` + `MAG_AGENT_KNOWLEDGE_PROVIDER=http` + 对话经 `mag-model-gateway` |
| **灾备/对照** | `platform` 或知识 `dify`（需显式改配置；不进默认 compose） |
| **控制台** | 平台 `/pp/*` 为 AI 主操作面；`/dify` 可选嵌入，不作为生产编排真源 |

---

## 8. 变更记录

| 日期 | 说明 |
|------|------|
| 2026-10-29 | 初版：门禁、分域达标、证据索引、发版手工清单；对齐 Scorecard P0-L3 |
| 2026-10-29 | G6/G7 关闭：`e2e_agent_ai.py`；histogram + Prometheus `mag-ai-slo` + Grafana；P1-X-1/X-2 关闭 |
| 2026-10-29 | D1 补齐对话状态机 + Agent 环 LLM/工具退避重试；e2e 覆盖 dialog CLARIFY/CANCEL |
