# AI 能力域成熟度评分卡（LangChain4j / mag-v2）

> **轮次**：P0-L3-2026-10-29（P0 落地后复评）  
> **前轮**：Baseline-2026-10-29（§4 保留）  
> **口径**：相对 Dify「功能基本对齐」+ 本平台生产级（≥ L3）  
> **边界**：不对齐插件市场 / Generation·ComfyUI；编排以现有 DAG + MCP 发布为准  
> **依据**：P0 代码修复 + 编译通过；完整 e2e/实验室重跑仍建议发版前补跑  
> **生产门禁与证据索引**：[AI_PROD_READINESS.md](AI_PROD_READINESS.md)

---

## 1. 成熟度等级（统一口径）

每个能力域独立打分，取整数档；**生产级 = 该域 ≥ L3，且 P0 域全部 ≥ L3**。

| 等级 | 含义 | 典型证据 |
|------|------|----------|
| **L0** 概念 | 文档/开关存在，不可靠 | 配置项、空实现 |
| **L1** 能跑通 | 主路径手工可演示 | 单次 chat/检索成功 |
| **L2** 功能对齐 | 对标 Dify 核心能力点齐全 | CRUD、白名单、版本、流式等 |
| **L3** 生产可用 | 安全/租户/限流/观测/回归齐 | e2e 绿、SLO、审计、失败降级 |
| **L4** 运营成熟 | 评测闭环、容量与变更治理 | 定期评测集、容量报告、演练记录 |

**出口准则**

- 宣称「生产级 Agent」：P0 域 **D1 / D2 / D3 / D5 / D6** 全部 ≥ L3  
- 宣称「生产级编排/多智能体」：另需 **D7 / D8** ≥ L3

---

## 2. 评分维度（每域 5 维，各 0–4）

算术平均四舍五入 ≈ 档位；若存在明确安全/隔离 P0 洞，档位可下调一档并在缺口中注明。

| 维 | 含义 |
|----|------|
| **F** 功能完整度 | 对标 Dify 该域能力点覆盖率 |
| **Q** 正确性/质量 | 评测集、金标、回归容差 |
| **S** 安全与多租户 | 鉴权 fail-closed、租户隔离、密钥轮换 |
| **R** 可靠性与性能 | 超时/重试/预算、降级、p95/错误率 |
| **O** 可运维性 | 指标、日志/留痕、告警、配置与发布 |

---

## 3. 能力域与「基本对齐」最低点

| 域 | Dify 对标 | 「基本对齐」最低功能点 | 生产级额外门禁 |
|----|-----------|------------------------|----------------|
| D1 对话 Agent | Chat/Agent | 多轮记忆、system prompt、流式、错误可读 | 会话隔离、预算、超时、run 留痕 |
| D2 工具/FC | Tools/MCP | 平台工具+MCP+白名单、schema 校验 | 调用审计、失败降级、SSRF/超时 |
| D3 知识 RAG | 知识库 | 入库/检索/hybrid/重排、管理 UI | 租户 SQL 隔离、评测 top1、服务降级 |
| D4 Prompt | Prompt | CRUD、版本、应用冻结版本 | 权限、变更审计、回滚 |
| D5 应用发布 | App+API Key | appKey 装配、apiKey 轮换、预检 | 密钥保管、禁用即时生效、调用配额 |
| D6 模型网关 | Provider | 多 Provider、计量、限流 | Key 不落日志、熔断、用量看板 |
| D7 可视化编排 | Workflow | DAG、并行、发布 MCP、`agent-app`/`duty-briefing` | 校验门禁、运行取消、节点预算 |
| D8 多智能体 | 多 Agent | 值班简报并行+汇总、HITL | 确定性采集失败不炸、汇总可降级、trace |
| D9 控制台体验 | Dify Console | 应用/知识/工作流/用量页可用 | 鉴权、租户切换、操作可追溯 |
| D10 并存/切换 | — | `local`/`platform`、知识 `http`/`dify` | 切换有文档与回归，默认生产路径单一 |

---

## 4. 首轮基线打分（Baseline-2026-10-29）

| 域 | F | Q | S | R | O | 均分 | **档位** | 证据锚点（摘要） |
|----|---|---|---|---|---|------|----------|------------------|
| D1 对话 | 3 | 3 | 2 | 2 | 2 | 2.4 | **L2** | Redis 多轮 + 流式 + 装配；空白 `runId`→`memoryId=default`；预算 JVM 内存 |
| D2 工具 | 3 | 2 | 2 | 2 | 2 | 2.2 | **L2** | 平台/知识/MCP 白名单；工作流 HTTP 有 SSRF 门，MCP URL 注册无对等门；工具审计偏薄 |
| D3 知识 | 4 | 3 | 3 | 3 | 2 | 3.0 | **L3** | [PHASE2_KNOWLEDGE_EVAL.md](PHASE2_KNOWLEDGE_EVAL.md)：租户 SQL 隔离、top1 5/5、宕机降级、管理页 |
| D4 Prompt | 4 | 2 | 2 | 3 | 2 | 2.6 | **L2** | CRUD/版本/restore/冻结已有；缺细粒度权限与变更审计 |
| D5 应用 | 3 | 3 | 1 | 3 | 2 | 2.4 | **L2** | 装配/预检/禁用即时；**rotate-key 的 UPDATE 未写 `api_key`**；无 per-app 配额 |
| D6 网关 | 3 | 3 | 3 | 2 | 3 | 2.8 | **L2** | 多 Provider、计量落库、用量页、Key fail-closed；**无上游熔断**；对话默认可直连 Ollama |
| D7 编排 | 4 | 3 | 3 | 3 | 2 | 3.0 | **L3** | DAG/并行/validate/取消/节点预算；`agent-app`/`duty-briefing` 节点；缺 AI 工作流 SLO/e2e 包 |
| D8 多智能体 | 4 | 3 | 3 | 2 | 2 | 2.8 | **L2** | 并行采集 `safeJson` 不炸；**汇总异常整 run FAILED**；HITL 在途；缺 duty e2e |
| D9 控制台 | 4 | 3 | 4 | 3 | 3 | 3.4 | **L3** | 应用/知识/工作流/用量/Prompt/MCP 页 + Sa-Token BFF + 租户切换 |
| D10 切换 | 4 | 3 | 4 | 3 | 2 | 3.2 | **L2**↓ | 双模式/双知识可切换；**默认路径未单一固化**（见下）→ 档位下调 |

**汇总**

| 口径 | 结果 |
|------|------|
| P0 域（D1/D2/D3/D5/D6）≥ L3 | **否**（仅 D3；D1/D2/D5/D6 为 L2） |
| D7/D8 ≥ L3 | **否**（D7 是，D8 否） |
| 本轮结论 | **未达「生产级 Agent」**；知识与控制台/编排主路径最接近 L3 |

**默认路径漂移（D10 下调依据）**

| 层 | `MAG_AGENT_MODE` | `MAG_AGENT_KNOWLEDGE_PROVIDER` |
|----|------------------|--------------------------------|
| `script/docker/.env`（实验室） | `local` | `http` |
| `docker-compose.mag-stack.yml` 未注入时 | 默认 **`platform`** | 默认 `http` |
| `mag-agent-service` `application.yml` | 默认 **`platform`** | — |
| 计划生产默认 | **local + http**；Dify 仅灾备 | |

另（基线时）：`MAG_AGENT_AI_GATEWAY_URL` 为空 → chat 可直连 Ollama（**已在 P0-L3 轮修复，见 §4b**）。

---

## 4b. P0 落地后复评（P0-L3-2026-10-29）

| 域 | F | Q | S | R | O | 均分 | **档位** | 相对基线变化 |
|----|---|---|---|---|---|------|----------|--------------|
| D1 对话 | 3 | 3 | 3 | 3 | 3 | 3.0 | **L3** | 禁 `default` memory；Redis 预算；流式可经网关 |
| D2 工具 | 3 | 3 | 3 | 3 | 3 | 3.0 | **L3** | MCP `allowed-hosts` SSRF；`/agent/v1/mcp/audit` |
| D3 知识 | 4 | 3 | 4 | 3 | 3 | 3.4 | **L3** | 应用/请求头租户透传 → knowledge search |
| D4 Prompt | 4 | 2 | 2 | 3 | 2 | 2.6 | **L2** | 未改（P1） |
| D5 应用 | 3 | 3 | 3 | 3 | 3 | 3.0 | **L3** | `updateApiKey`；列表脱敏；`quota_per_hour` |
| D6 网关 | 3 | 3 | 3 | 3 | 3 | 3.0 | **L3** | Provider 熔断；生产默认经网关；`/model/v1/circuit` |
| D7 编排 | 4 | 3 | 3 | 3 | 2 | 3.0 | **L3** | 维持 |
| D8 多智能体 | 4 | 3 | 3 | 3 | 3 | 3.2 | **L3** | 汇总失败 → DEGRADED 文案，非整 run FAILED |
| D9 控制台 | 4 | 3 | 4 | 3 | 3 | 3.4 | **L3** | 维持 |
| D10 切换 | 4 | 3 | 4 | 3 | 3 | 3.4 | **L3** | compose/yml/`.env` 默认 `local` + 网关 |

**汇总（本轮）**

| 口径 | 结果 |
|------|------|
| P0 域（D1/D2/D3/D5/D6）≥ L3 | **是** |
| D7/D8 ≥ L3 | **是** |
| 本轮结论 | **可达「生产级 Agent」与「生产级编排/多智能体」宣称**（需发版前补跑回归证据） |

### 已关闭的 P0

| ID | 关闭说明 |
|----|----------|
| P0-D1-1 | `resolveMemoryId`：空白/`default` → `run-{uuid}` |
| P0-D1-2 | `MagAgentBudgetService` 改 Redis；gateway 流式 Bean |
| P0-D2-1 | `mag.agent.mcp.allowed-hosts` + `assertUrlAllowed` |
| P0-D2-2 | `MagMcpCallAudit` + `GET /agent/v1/mcp/audit` |
| P0-D3-1 | `MagAppKnowledgeContext.tenantId` + `X-Mag-Tenant-Id` |
| P0-D5-1 | `AgentAppMapper.updateApiKey` |
| P0-D5-2 | 列表 `apiKeyMasked`；`quota_per_hour` + Redis 小时配额 |
| P0-D6-1 | `MagProviderCircuitBreaker`；`.env` 默认 gateway URL |
| P0-D10-1 | yml/compose 默认 `local`；知识 `http`；网关主路径 |

---

## 5. 剩余缺口（P1，不挡本轮 L3 宣称）

| ID | 域 | 缺口 |
|----|----|------|
| P1-D4-1 | D4 | Prompt 变更缺细粒度权限与 who/before/after 审计 |
| P1-D7-1 | D7 | validate 已进 `e2e_agent_ai.py`；仍缺 cancel + agent 节点固定 **run** 冒烟 |
| P1-D8-2 | D8 | duty 信封已进 e2e；HITL 待批状态持久化仍缺 |
| P1-D9-1 | D9 | 审计中心 ACTION_MAP 未覆盖完整 AI 操作类别 |
| ~~P1-X-1~~ | 跨域 | **已关闭**：`backend/scripts/e2e_agent_ai.py`（§5 / G6） |
| ~~P1-X-2~~ | 跨域 | **已关闭**：`mag-ai-slo` 告警组 + Grafana uid `mag-ai-slo`（G7） |

---

## 6. 跨域生产门禁快照（P0-L3）

| 门禁 | 本轮状态 | 说明 |
|------|----------|------|
| 默认路径仅 LC4j local + 知识 http | **满足** | `.env` / compose / yml 对齐；chat/stream 默认可经网关 |
| 密钥环境注入 + fail-closed | **满足** | 含 MCP URL 白名单 fail-closed |
| 固定回归包 | **满足** | `e2e_agent_ai.py` 覆盖租户/chat/rotate/MCP/duty/工作流 validate/网关；PHASE2 评测补充 |
| SLO 可查 | **满足** | histogram + Prometheus `mag-ai-slo`（chat/知识/网关/工作流 p95 与错误率）+ Grafana |
| 配置/Prompt/应用可回滚 | **满足** | Prompt restore + 应用冻结；rotate 已修 |

---

## 7. 下轮评估检查清单

发版前或每季度：

1. 重填 §4b 五维表，更新日期与轮次名  
2. 证据列链到 e2e 脚本输出、评测表、Grafana  
3. 仅维护「阻碍 L3/L4」的 P1，不做功能堆砌清单  
4. 发版前：`python mag-v2/backend/scripts/e2e_agent_ai.py` 须 ALL PASS；抽检 Prometheus `mag-ai-slo`  

**已挂自动化（G6）**：`e2e_agent_ai.py`（租户隔离、chat/runId、rotate、MCP 非法 host、duty 信封、工作流 validate、网关负例）  

**仍建议加深**

- 知识：扩 [PHASE2 评测集](PHASE2_KNOWLEDGE_EVAL.md)  
- 工作流：cancel + `agent-app`/`duty-briefing` **run** 冒烟  
- HITL：待批持久化（P1-D8-2）

---

## 8. 证据速查（与 AI_PROD_READINESS §4 同步）

| 域 | 主证据 | 缺口证据 |
|----|--------|----------|
| D1 | chat/runId；`MagDialogStateMachine`；`RetryingChatModel`；e2e dialog | 流式 LLM 重试可选 |
| D2 | `MagMcpToolRegistry`；`e2e_agent_ai.py` 非法 host | 审计页抽检 |
| D3 | [PHASE2_KNOWLEDGE_EVAL.md](PHASE2_KNOWLEDGE_EVAL.md)；e2e 跨租户 | 扩语料评测 |
| D4 | PHASE2 阶段3 Prompt 验收 | 权限/审计 P1 |
| D5 | `MagAppAssemblyService`；e2e rotate-key | — |
| D6 | 熔断/用量；Prometheus/Grafana `mag-ai-slo` | 通知渠道按环境 |
| D7 | Validator；e2e validate agent 类型 | cancel + run 冒烟 |
| D8 | `DutyBriefingService`；e2e duty 信封 | HITL 持久化 |
| D9 | `/pp/agent-app` 等控制台 | ACTION_MAP 不全 |
| D10 | compose/yml/`.env` 默认 local+http+gateway | 灾备演练记录 |

完整门禁签字表与发版勾选清单见 [AI_PROD_READINESS.md](AI_PROD_READINESS.md)。

---

## 9. 变更记录

| 日期 | 轮次 | 说明 |
|------|------|------|
| 2026-10-29 | Baseline-2026-10-29 | 首轮基线：桌面对照实现与 PHASE2/阶段3 验收打分；列出阻碍 L3 的 P0/P1 |
| 2026-10-29 | P0-L3-2026-10-29 | 落地 P0（D1/D2/D3/D5/D6/D8/D10）；P0 域与 D7/D8 复评 ≥ L3 |
| 2026-10-29 | — | 增补 §8 证据速查；挂接 AI_PROD_READINESS |
| 2026-10-29 | P0-L3-2026-10-29 | G6/G7 关闭：`e2e_agent_ai.py` + `mag-ai-slo`；P1-X-1/X-2 关闭 |
| 2026-10-29 | P0-L3-2026-10-29 | 对话状态机 + Agent 环失败重试落地；e2e dialog 23 checks |
