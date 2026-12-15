# 工作流节点补全技术方案（对齐 Dify 节点面板）

> 版本：v1.0 ｜ 日期：2026-10-27 ｜ 基线：`mag-v2`（前端 Vue 3 + Vue Flow 1.48，后端 Spring Boot 多模块）
> 范围：`循环/迭代` → `代码执行` → `文档提取器` → `参数提取器/变量赋值` → `人工介入`

---

## 0. 现状与硬约束

### 0.1 现状

当前工作流有 10 种节点，全部通过 SPI 注册：

| 分组 | 节点 |
|---|---|
| 入口/出口 | `start`、`end` |
| 基础 | `llm`、`knowledge`、`template` |
| 逻辑 | `if-else`、`question-classifier`、`aggregator` |
| 工具 | `http`、`condition`（旧） |

新增节点的注册成本极低——[WorkflowNodeRegistry.java](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowNodeRegistry.java) 构造注入 `List<WorkflowNodeExecutor>`，**加一个 Spring Bean 即完成注册**。真正的工作量在「引擎调度模型」和「前端画布能力」两处。

### 0.2 三条硬约束（决定方案形态）

**约束 A：图上不允许任何环。**
[WorkflowGraphValidator.detectCycle()](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowGraphValidator.java#L239-L260) 用三色 DFS，任意环直接 `error`。
→ 循环**不能**用「连线回指」实现，必须做成**容器节点 + 内嵌子图**（子图放在 `config.subGraph`，不进顶层 `nodes`）。

**约束 B：`NodeContext` 不持有引擎引用。**
[WorkflowNodeExecutor.NodeContext](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/node/WorkflowNodeExecutor.java#L23-L29) 只携带 `nodeId / nodeName / config / vars / runId / tenantId / userId`。
→ 容器节点执行子图，需要一个**由引擎注入的回调**（`SubGraphInvoker`），而不是让节点自己去注入 `MagLlmWorkflowExecutor`（会形成 Spring 构造器循环依赖）。

**约束 C：取消登记只在进程内存。**
[WorkflowRunRegistry.java](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowRunRegistry.java) 只有 `Map<String, AtomicBoolean>`。
→ 子图运行的取消必须**按 runId 前缀传播**；人工介入的「暂停/恢复」必须**落库**，否则重启即丢。

### 0.3 引擎现状（改造基点）

[MagLlmWorkflowExecutor.execute()](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/MagLlmWorkflowExecutor.java#L93-L271) 是**拓扑波次 DAG 调度**：

```
for (round = 0 .. nodes.size()+1)
    ready = readyNodes(...)              // 入边全部已决 && 至少一条激活
    futures = ready.map(id -> nodePool.submit(runNode))
    逐个 get(timeout) → trace → vars.putNode → 激活出边
    markSkipped(...)                     // 分支未命中的下游提前标记 SKIPPED
```

关键私有成员：

| 成员 | 位置 | 用法 |
|---|---|---|
| `MAX_NODES_EXECUTED = 200` | L42 | 常量，运行级 |
| `readyNodes(...)` | L359 | 就绪集计算 |
| `edgeActive(edge, branch)` | L394 | `branch == null` 只走 `always` 出边 |
| `runNode(...)` | L404 | 取 executor → 重试(≤5) → watchdog → 异常兜底 |
| `nodeTimeoutMs(node)` | L472 | `config.timeoutMs`，夹在 1000~300000，默认 120000 |

**改造要点：把 L131-L248 的「图级调度」抽成 `runGraph(JsonNode root, WorkflowVariables vars, String runId, ...)`**，顶层 `execute()` 与容器节点子图共用同一实现。这是 P1 的地基。

---

## 1. 总体设计原则

1. **容器节点 + 内嵌子图**：循环/迭代不改变顶层图结构，子图是节点配置的一部分。
2. **零侵入注册**：新节点 = 新 `@Component` 实现 `WorkflowNodeExecutor`；不修改 `WorkflowNodeRegistry`。
3. **能力下沉到横切清单**：每加一个节点类型，必须同步 6 处（见 §2）。
4. **默认关闭高风险能力**：代码执行、人工介入的超时自动通过，均以配置开关控制，默认 `false`。
5. **可验收**：每个阶段给出可执行的验收用例，不以「代码写完」为完成标准。

---

## 2. 横切改造清单（所有阶段共用）

### 2.1 后端

| # | 文件 | 改动 |
|---|---|---|
| B1 | [WorkflowGraphValidator.java#L24](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowGraphValidator.java#L24-L27) | `SUPPORTED_TYPES` 增加新类型 |
| B2 | [validateConfig()](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowGraphValidator.java#L175-L237) | 为每个新类型增加必填校验分支 |
| B3 | [validateVariableRefs()](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowGraphValidator.java#L291) | 支持「子图作用域」：子图内变量集 = 父级全局 ∪ 子图本地变量 |
| B4 | [WorkflowVariables.java](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowVariables.java) | 新增 `fork()`（隔离出子作用域）、`putLocal()`、`snapshotToJson()` / `restore()` |
| B5 | [MagLlmWorkflowExecutor.java](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/MagLlmWorkflowExecutor.java#L131-L248) | 抽出 `runGraph()`；新增 `SubGraphInvoker`；节点预算改为运行级共享计数器 |
| B6 | [WorkflowRunRegistry.java](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowRunRegistry.java) | 支持 `runId` 前缀级取消 |
| B7 | `nodeTimeoutMs()` L472 | 容器类型上限放宽到 600000 |

### 2.2 前端（单文件 2400 行，改动集中）

| # | 位置 | 改动 |
|---|---|---|
| F1 | [workflow.ts#L7-L17](file:///e:/GeoAgent/mag-stack/mag-v2/web/src/api/mag/workflow.ts#L7-L17) | `WorkflowNodeType` 联合类型增加新成员 |
| F2 | [index.vue#L72](file:///e:/GeoAgent/mag-stack/mag-v2/web/src/views/workflow/index.vue#L72-L83) | `NODE_META` 增加 label/icon/color/hint/group |
| F3 | [branchesOf()](file:///e:/GeoAgent/mag-stack/mag-v2/web/src/views/workflow/index.vue#L200) | 容器节点返回 `[]`；人工介入返回 `approved/rejected/timeout` |
| F4 | [outputKeysOf()](file:///e:/GeoAgent/mag-stack/mag-v2/web/src/views/workflow/index.vue#L571) | 为新类型补充输出键（供变量面板） |
| F5 | [collectAncestors()](file:///e:/GeoAgent/mag-stack/mag-v2/web/src/views/workflow/index.vue#L558) | 子图节点不参与顶层祖先计算 |
| F6 | 配置面板 `v-else-if` 分支链 | 每个新类型一段表单 |
| F7 | 画布 | **抽出 `<WorkflowCanvas>` 组件**（P1 硬前置，子流程编辑必需） |

### 2.3 新类型总表

| type | 中文名 | 分组 | 输出键 |
|---|---|---|---|
| `iteration` | 迭代 | 逻辑 | `output`(数组)、`length` |
| `loop` | 循环 | 逻辑 | `output`、`iterations` |
| `code` | 代码执行 | 工具 | `output`、`stdout`、`stderr`、`exitCode` |
| `document-extractor` | 文档提取 | 基础 | `text`、`chars`、`mime`、`chunks` |
| `parameter-extractor` | 参数提取 | 逻辑 | `params` + 每个参数展平 |
| `variable-assigner` | 变量赋值 | 逻辑 | 每个赋值名的值 |
| `human-approval` | 人工介入 | 交互 | `approved`、`form`、`operatorId`、`operatedAt` |

---

## 3. P1 循环 / 迭代

### 3.1 两种语义

| | `iteration`（迭代） | `loop`（循环） |
|---|---|---|
| 驱动 | 数组元素 | 条件表达式 |
| 次数 | `len(input)` 固定 | `1..maxIterations` 动态 |
| 并发 | 支持 `maxConcurrency` | 串行（下一轮依赖上一轮） |
| 典型场景 | 批量文件解析、批量检索 | 反复检索直到信息足够、轮询 |
| 内部变量 | `item`、`index` | `iterationIndex`、上一轮输出 |

### 3.2 图 Schema

```jsonc
// iteration
{
  "id": "iter1",
  "type": "iteration",
  "name": "批量处理",
  "config": {
    "inputVar": "{{start.items}}",        // 必填，解析为 List
    "itemVar": "item",                     // 默认 item
    "indexVar": "index",                   // 默认 index
    "maxConcurrency": 4,                   // 1..8，默认 1
    "errorStrategy": "fail",               // fail | continue | remove
    "outputVar": "results",                // 可选，同时写全局别名
    "timeoutMs": 600000,
    "subGraph": {
      "nodes": [
        { "id": "s_in",  "type": "start", "name": "迭代输入", "config": {} },
        { "id": "n1",    "type": "llm",   "name": "处理", "config": { "prompt": "处理 {{item.title}}" } },
        { "id": "s_out", "type": "end",   "name": "迭代输出", "config": { "outputs": [{ "key": "text", "value": "{{n1.text}}" }] } }
      ],
      "edges": [
        { "source": "s_in", "target": "n1" },
        { "source": "n1",   "target": "s_out" }
      ]
    }
  }
}
```

```jsonc
// loop
{
  "id": "loop1",
  "type": "loop",
  "name": "反复检索",
  "config": {
    "condition": "{{q1.result}} == false",   // 必填，为 true 继续，false 退出
    "maxIterations": 10,                     // 1..100，默认 10
    "conditionVar": "loopResult",            // 子图结果别名，每轮覆盖
    "timeoutMs": 600000,
    "subGraph": { "nodes": [], "edges": [] }
  }
}
```

**设计要点**
- `subGraph` 是独立对象，**不进入顶层 `nodes` 数组** → 绕开「只能一个 start」与顶层环检测。
- 子图内部**自身仍禁止成环**（`detectCycle` 复用），容器的「重复」是运行时语义，不是图语义。
- 子图 `start` 是虚拟入口，不需要用户填 schema；它只承载引擎注入的局部变量。

### 3.3 后端执行器

`IterationNodeExecutor implements ContainerNodeExecutor`：

```java
public interface ContainerNodeExecutor extends WorkflowNodeExecutor {
    /** 引擎注入 invoker，节点不感知引擎实现 */
    NodeResult execute(NodeContext ctx, SubGraphInvoker invoker) throws Exception;
}

public interface SubGraphInvoker {
    SubGraphOutcome invoke(JsonNode subGraph,
                           WorkflowVariables scope,      // 已 fork + 注入局部变量
                           String childRunId,
                           int attemptIndex);
}
```

引擎在 `runNode()` 中：

```java
WorkflowNodeExecutor ex = registry.get(type);
NodeResult result = (ex instanceof ContainerNodeExecutor c)
    ? c.execute(ctx, this::invokeSubGraph)     // 引擎私有方法，内部调 runGraph()
    : ex.execute(ctx);
```

**选这个方案而不是 `@Lazy` 注入 facade 的原因**：节点与引擎零耦合、可单测（mock invoker 即可）、不会因新增容器节点而增加 Spring 图复杂度。

`IterationNodeExecutor` 主流程：

```java
List<Object> items = asList(ctx.vars().resolve(config.inputVar));   // 缺失 → ServiceException
int conc = clamp(config.maxConcurrency, 1, maxConcurrency);
ExecutorService pool = iterationPool;                              // 与 nodePool 隔离
List<Future<SubGraphOutcome>> fs = items.map((it, i) -> pool.submit(() -> {
    WorkflowVariables scope = ctx.vars().fork();                    // 读父、写子
    scope.putLocal(itemVar, it);
    scope.putLocal(indexVar, i);
    return invoker.invoke(subGraph, scope, ctx.runId() + ":" + ctx.nodeId() + "#" + i, i);
}));
// 收集：errorStrategy 决定 fail-fast / 跳过 / 剔除
// 输出：outputs = { "output": [每次 end 的 final], "length": items.size() }
```

`LoopNodeExecutor` 主流程：

```java
for (int i = 0; i < maxIterations; i++) {
    if (!truthy(scope.resolve(condition))) break;                  // 条件为假退出
    WorkflowVariables scope = ctx.vars().fork();
    scope.putLocal("iterationIndex", i);
    SubGraphOutcome o = invoker.invoke(subGraph, scope, childRunId(i), i);
    ctx.vars().putAlias(conditionVar, o.finalValue());             // 回灌，供下一轮条件求值
    last = o;
}
outputs = { "output": last.finalValue(), "iterations": actualCount }
```

### 3.4 引擎改造细节

**(1) 抽出 `runGraph`**

```java
private ExecResult runGraph(JsonNode root, WorkflowVariables vars, String runId,
                            Long tenantId, Long userId, Consumer<Map<String,Object>> events,
                            NodeBudget budget) {
    // 原 L131-L248 主体；MAX_NODES_EXECUTED 改成 budget.tryAcquire(n)
}
```

`NodeBudget` 是运行级共享计数器（`AtomicInteger`），父子运行共用同一实例：

```java
static final class NodeBudget {
    private final int limit;
    private final AtomicInteger used = new AtomicInteger();
    boolean tryAcquire(int n) { return used.addAndGet(n) <= limit; }
}
```
→ 10 条数据 × 3 节点 = 30，嵌套后仍然受控，避免「迭代里套循环」把 JVM 打爆。

**(2) 线程池隔离（防饥饿）**

新增 `iterationPool`：

```java
this.iterationPool = Executors.newFixedThreadPool(
    maxIterationConcurrency, daemonFactory("wf-iter-"));
```

必须与 `nodePool` 分离。否则「迭代并发 4 × 每子图 2 节点」会把 `nodePool` 占满，而子图调度又在等 `nodePool` → **死锁**。

**(3) 取消传播**

`WorkflowRunRegistry` 增加前缀匹配：

```java
public boolean isCancelled(String runId) {
    String cur = runId;
    while (true) {
        AtomicBoolean f = cancelFlags.get(cur);
        if (f != null && f.get()) return true;
        int idx = cur.lastIndexOf(':');
        if (idx < 0) return false;
        cur = cur.substring(0, idx);        // run1:iter1#3 → run1:iter1 → run1
    }
}
```
子 runId 规范：`{rootRunId}:{nodeId}#{index}`。取消根运行，所有子运行在下一次 `isCancelled` 检查点自然退出。

**(4) 超时**

```java
private long nodeTimeoutMs(JsonNode node) {
    String type = node.path("type").asText("");
    long cap = CONTAINER_TYPES.contains(type) ? 600_000 : 300_000;
    ...
}
```

**(5) 结构化 trace**

子图 trace 条目增加 `parentNodeId` 与 `path`（`iter1/3/n1`），前端才能渲染树。父节点 trace 增加 `children` 计数。

### 3.5 校验器改动

```java
SUPPORTED_TYPES = Set.of(..., "iteration", "loop");

case "iteration" -> {
    if (c.path("inputVar").asText("").isBlank()) error("迭代节点 inputVar 不能为空");
    validateSubGraph(id, c.path("subGraph"), errors, /*allowIteration=*/depth < 2);
}
case "loop" -> {
    if (c.path("condition").asText("").isBlank()) error("循环节点 condition 不能为空");
    int max = c.path("maxIterations").asInt(10);
    if (max < 1 || max > 100) error("maxIterations 必须在 1..100");
    validateSubGraph(id, c.path("subGraph"), errors, depth < 2);
}
```

`validateSubGraph`：递归调用 `validate()` 的同构逻辑，但
- 允许且要求**恰好一个** `start`、**至少一个** `end`；
- 子图内 `start` 的入边规则同顶层；
- **禁止嵌套深度 ≥ 2**（warning），防止 3 层嵌套造成不可控的节点爆炸；
- 子图内变量引用校验时，把 `itemVar` / `indexVar` / `iterationIndex` 加入可用全局集。

### 3.6 前端改动

**(a) 硬前置：抽 `<WorkflowCanvas>`**

当前画布与配置面板、变量面板、调试面板全部挤在 [index.vue](file:///e:/GeoAgent/mag-stack/mag-v2/web/src/views/workflow/index.vue)（约 2400 行）。子流程编辑必须有独立画布实例。

```
components/WorkflowCanvas.vue
  props:  nodes, edges, readonly, height, showMiniMap
  emits:  update:nodes, update:edges, node-contextmenu, edge-contextmenu,
          pane-contextmenu, selection-change, node-dblclick
  内部：   VueFlow + 背景 + 小地图 + 控件 + 对齐辅助线 + 框选
```

顶层编辑器与子流程弹窗**共用**该组件；撤销栈按实例隔离（`useHistory(instanceKey)`）。

**(b) 子流程编辑入口**

- 容器节点卡片显示「N 个节点 / M 条连线」+「编辑子流程」按钮；
- 双击节点 → `el-dialog`（`width: 92%`、`height: 80vh`）内嵌 `<WorkflowCanvas>`；
- 弹窗工具栏：返回、校验子图、变量面板（含 `item` / `index` 分组）。

**(c) 配置面板**

```
输入数组  inputVar       [变量选择器]
元素变量名 itemVar       [item]
索引变量名 indexVar      [index]
最大并发  maxConcurrency [1..8 步进器]
异常策略  errorStrategy  [终止 / 继续 / 剔除该元素]
```

**(d) 变量面板**

进入子图时，`start` 分组替换为「局部变量」分组（`item` / `index`），并保留父级只读变量（灰显，hover 提示「来自父级，子流程内只读」）。

**(e) 画布渲染**

容器节点使用加宽卡片（`min-width: 260px`），左侧一条竖向 accent bar 表示容器；运行中显示 `3/10` 进度徽标（由 SSE `iteration_progress` 事件驱动）。

### 3.7 验收标准

| # | 用例 | 期望 |
|---|---|---|
| A1 | 迭代输入 10 条、并发 4 | 子图执行 10 次；`output` 长度 10；总耗时 ≈ ⌈10/4⌉ × 单次 |
| A2 | 子图内 `{{item.title}}` | 每条数据渲染正确 |
| A3 | 第 3 条子图节点失败 + `errorStrategy=continue` | 第 3 条输出为 `null` 占位，其余成功；总状态 SUCCEEDED |
| A4 | `errorStrategy=fail` | 整体 FAILED，错误信息含元素索引 |
| A5 | 循环 `maxIterations=5`，条件第 3 轮为假 | `iterations=3`，不跑第 4/5 轮 |
| A6 | 顶层运行取消 | 所有子运行在 1s 内退出，trace 有 `CANCELLED` |
| A7 | 迭代 100 条 × 每子图 5 节点 | 触发 `max-nodes-per-run` 上限，返回明确错误而非 OOM |
| A8 | 子图内成环 | 保存/运行时校验报「工作流存在环」，定位到子图节点 |
| A9 | 画布刷新 | 容器节点位置与子图内容完整还原（`config.subGraph` 持久化） |

### 3.8 风险

| 风险 | 影响 | 缓解 |
|---|---|---|
| `nodePool` 线程饥饿 | 死锁 | 独立 `iterationPool`（已设计） |
| 迭代并发 × 子图节点 = 瞬时并发过高 | 下游 LLM/知识库被打满 | `maxConcurrency ≤ 8` 硬上限 + 全局限流器 |
| 子图校验递归实现重复 | 维护成本 | `validate()` 参数化 `scope` 参数，不新写一套 |
| 2400 行单文件强行抽组件 | 回归风险 | 抽组件期间只移动代码、不改逻辑，逐屏对比验收 |

---

## 4. P2 代码执行

### 4.1 沙箱选型

| 方案 | 隔离强度 | 语言 | 运维成本 | 结论 |
|---|---|---|---|---|
| JVM + GraalJS | 中 | 仅 JS | 低 | 排除（Python 是刚需） |
| WASM（wasmtime + pyodide） | 高 | JS/Py | 中高 | 备选 |
| **nsjail + 独立容器** | 高 | Py/JS | 中 | **推荐**（Dify 同款思路） |
| Firecracker microVM | 极高 | 任意 | 高 | 过度设计 |

**推荐：独立 sidecar `mag-code-runner`**，Python + nsjail，回环绑定，与主服务只走 HTTP。

### 4.2 沙箱基线策略

| 维度 | 值 |
|---|---|
| 网络 | 完全禁用（`--disable_clone_newnet`，无 NIC） |
| 文件系统 | 根只读，仅 `/tmp` tmpfs 64MB |
| 内存 | 256MB（`RLIMIT_AS`） |
| CPU | 1 核，`RLIMIT_CPU` = 墙钟 |
| 墙钟 | 默认 10s，上限 30s |
| 输出 | stdout/stderr 各 1MB 上限，超出截断并标记 `truncated` |
| 用户 | 非 root（uid 65534），`cap_drop: ALL` |
| 并发 | 信号量 4，超出排队（队列 32，满则 503） |
| 进程数 | `RLIMIT_NPROC = 16`（防 fork bomb） |

### 4.3 Runner API

```http
POST /run
X-Mag-Code-Runner-Key: <secret>
{
  "lang": "python" | "javascript",
  "code": "import sys, json\ndata=json.load(sys.stdin)\nprint(json.dumps({'x': data['a']*2}))",
  "stdin": "{\"a\": 21}",
  "timeoutMs": 10000
}
→ 200
{
  "ok": true, "exitCode": 0, "stdout": "...", "stderr": "",
  "durationMs": 87, "truncated": false
}
```

**输入通过 stdin 传 JSON，不做代码字符串拼接**，从根本上消除注入面。

### 4.4 部署形态

```yaml
mag-code-runner:
  build: ./script/docker/code-runner
  container_name: mag-code-runner
  restart: unless-stopped
  read_only: true
  tmpfs:
    - /tmp:size=64m,noexec,nosuid
  mem_limit: 512m
  cpus: 1.0
  cap_drop: [ALL]
  cap_add: [SYS_ADMIN]           # nsjail 需要（见风险）
  security_opt: [no-new-privileges]
  networks: [mag-internal]       # 独立内网，无 egress
```

`mag-internal` 为 `internal: true` 的 Docker 网络 → 容器无法访问外网，只能被 `mag-server` 访问。

### 4.5 `CodeNodeExecutor`

配置：

```jsonc
{
  "language": "python",
  "code": "...",
  "inputs": [
    { "name": "a", "value": "{{h1.body.count}}" },
    { "name": "rows", "value": "{{k1.result}}" }
  ],
  "outputMode": "json",     // json（取 stdout 最后一个合法 JSON）| raw
  "timeoutMs": 10000
}
```

执行：

1. 渲染 `inputs` → `Map<String,Object>` → `objectMapper.writeValueAsString` 作为 stdin；
2. `POST /run`；
3. `outputMode=json` 时从 stdout **最后一个可解析的 JSON 行/块**提取 `Map` 作为输出；失败则回落到 `output = stdout`；
4. 输出：`{ output, stdout, stderr, exitCode, durationMs }`。

`CodeRunnerClient`：`RestTemplate`，connect 3s，read = `timeoutMs + 5000`；非 200 或 `ok=false` 抛 `ServiceException`（由引擎按重试策略处理）。runner 未配置时直接抛「代码执行未启用」。

### 4.6 前端

- 节点 `code`，group「工具」，icon `</>`
- 配置面板：
  - 语言下拉（Python / JavaScript）
  - 代码编辑区：项目当前**无代码编辑器依赖**（`package.json` 无 monaco/codemirror）。首版用 `<textarea>` + 等宽字体 + Tab 缩进处理；若后续要体验对齐 Dify，再引入 `monaco-editor`（约 +2MB gzip，走动态 import）
  - 输入变量映射表（`name` ← 变量选择器），支持增删行
  - 输出说明（固定四项）+ 超时
- 变量面板在 code 节点配置态可插入（现有 `insertTarget()` 已支持 textarea）

### 4.7 验收标准

| # | 用例 | 期望 |
|---|---|---|
| C1 | `print("hello")` | `stdout=hello`，`exitCode=0` |
| C2 | 从 stdin 读 JSON 并计算 | `output.x == 42` |
| C3 | `while True: pass` | 10s 后 kill，`ok=false`，`stderr` 含 timeout 标记 |
| C4 | `import urllib.request; urllib.request.urlopen("http://1.1.1.1")` | 网络错误（无网） |
| C5 | `open("/etc/passwd").read()` | 只读 FS 拒绝或空 |
| C6 | 打印 5MB | stdout 被截断为 1MB，`truncated=true` |
| C7 | 并发 10 次 | 4 并发 + 排队，无 OOM |
| C8 | `mag.workflow.code.enabled=false` | 节点直接报「未启用」，不发起外呼 |

### 4.8 风险

| 风险 | 缓解 |
|---|---|
| 容器内 nsjail 需要 `CAP_SYS_ADMIN`，部分合规环境不允许 | 提供降级模式：`subprocess + setrlimit + 无网 + 非 root`（隔离弱于 nsjail），并在配置项 `mag.workflow.code.isolation=nsjail\|process` 明确标注；默认 `enabled=false` |
| 恶意代码挖矿/横向 | 独立 `internal` 网络 + `cpulimit` + 进程数限制 + 每分钟执行配额 |
| runner 单点 | 无状态可水平扩容；`mag-server` 侧配置多个 endpoint 轮询 |

---

## 5. P3 文档提取器

### 5.1 现状

`mag-knowledge-service` 已引入 Tika 2.9.2（`tika-core` + `tika-parsers-standard-package`，见 [pom.xml](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-knowledge-service/pom.xml#L57-L67)），但 [MagKnowledgeController](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-knowledge-service/src/main/java/org/mag/knsvc/web/MagKnowledgeController.java) 只有「上传→解析→切片→向量化」的完整链路，**没有「只解析不落库」端点**。

### 5.2 新增端点

```http
POST /knowledge/v1/parse
{
  "source": "url" | "base64" | "documentId",
  "url": "https://...",            // source=url
  "contentBase64": "...",          // source=base64
  "fileName": "report.pdf",        // 供 Tika 判 MIME 提示
  "documentId": 123,               // source=documentId（复用已入库文件）
  "maxChars": 200000,
  "chunk": { "enabled": false, "size": 1000, "overlap": 100 }
}
→ { "text": "...", "chars": 12345, "mime": "application/pdf",
    "truncated": false, "chunks": [{"index":0,"text":"..."}] }
```

实现要点：
- `AutoDetectParser` + `BodyContentHandler(-1)` + `Metadata`
- 上限：单文件 20MB、解压炸弹防护（Tika `SecureContentHandler` 的 `10 * 文件大小` 阈值）
- MIME 白名单：`application/pdf`、`application/vnd.openxmlformats-officedocument.*`、`text/plain`、`text/markdown`、`text/html`、`text/csv`
- 不落库、不向量化、不写审计表
- 超时 60s（Tika 解析在独立线程 + 硬中断）
- `source=url` 走 SSRF 防护：域名白名单 + 禁止私网地址（复用 `HttpNodeExecutor` 已有的白名单逻辑）

### 5.3 节点 `document-extractor`

```jsonc
{
  "sourceType": "url",          // url | variable | documentId
  "url": "{{start.fileUrl}}",   // sourceType=url
  "variable": "{{start.file}}", // sourceType=variable（file 变量：{fileId,url,name}）
  "documentId": 0,
  "maxChars": 200000,
  "chunkEnabled": false,
  "chunkSize": 1000,
  "chunkOverlap": 100,
  "timeoutMs": 60000
}
```

输出：`text`（全量，超 `maxChars` 截断并置 `truncated=true`）、`chars`、`mime`、`chunks`。

### 5.4 隐藏依赖：文件变量类型

Dify 的文档提取器吃的是「文件变量」。当前 `start` 节点变量 schema 只有标量/数组，需要扩展：

```jsonc
{ "name": "file", "type": "file", "required": true }
```
运行时值形状：

```json
{ "fileId": 12, "name": "a.pdf", "size": 12345, "mime": "application/pdf", "url": "..." }
```

前端 `start` 配置面板加「文件」类型；调试面板对该类型渲染上传控件（复用 `/knowledge/v1/documents/upload`，取其返回的 `documentId` 填入 `fileId`）。
**若本阶段不想扩文件类型**，可先只支持 `url` 与 `documentId` 两种来源，`variable` 作为后续增量。

### 5.5 前端

- 节点 `document-extractor`，group「基础」
- 配置：来源三选一（切换显示对应输入）、最大字符数、切片开关 + size/overlap、超时
- 节点卡片显示 `text` 前 40 字预览（运行后）

### 5.6 验收标准

| # | 用例 | 期望 |
|---|---|---|
| D1 | 传入 2MB PDF URL | `text` 非空，`mime=application/pdf` |
| D2 | 传 DOCX | 段落完整提取，中文不乱码 |
| D3 | 25MB 文件 | 拒绝，提示超过 20MB |
| D4 | URL 指向 `127.0.0.1` | SSRF 拦截 |
| D5 | `maxChars=1000` | `text` 长度 ≤1000，`truncated=true` |
| D6 | `chunk.enabled=true, size=500, overlap=50` | `chunks` 非空，相邻块重叠 50 字符 |
| D7 | 扫描件 PDF（纯图片） | `text` 为空 + `warning` 提示「未提取到文本，可能为扫描件」 |

---

## 6. P4 参数提取器 + 变量赋值

成本最低的两个节点，一次交付。

### 6.1 `parameter-extractor`（参数提取器）

**配置**

```jsonc
{
  "input": "{{llm1.text}}",
  "instruction": "从文本中提取地名、震级、发震时刻",
  "model": "gpt-4o-mini",
  "temperature": 0,
  "params": [
    { "name": "place",     "type": "string", "description": "地名",     "required": true,  "enum": [] },
    { "name": "magnitude", "type": "number", "description": "震级",     "required": false, "enum": [] },
    { "name": "level",     "type": "string", "description": "烈度等级", "required": false, "enum": ["Ⅰ","Ⅱ","Ⅲ"] }
  ]
}
```

**实现**

1. 构造 `system` prompt：

```
你是信息抽取器。只输出一个 JSON 对象，不要解释、不要 Markdown 代码块。
字段定义：
- place (string, 必填): 地名
- magnitude (number, 可选): 震级
- level (string, 可选, 枚举 Ⅰ|Ⅱ|Ⅲ): 烈度等级
缺失字段填 null。
```

   `user` = `input` 渲染后的原文。

2. 调 [WorkflowModelClient.chat()](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowModelClient.java#L41-L88)（复用现有网关通道与密钥治理，不直连厂商）。

3. 解析：先剥离 ```` ```json ```` 围栏 → `readTree` → 取第一个 `{` 到最后一个 `}` 兜底。

4. 校验与类型转换：
   - `required` 缺失 → 第一次重试（把错误写回 messages：「上一次输出缺少必填字段 place，请只输出 JSON」），第二次仍失败则 `ServiceException`
   - `number` 字符串 → `Double`；无法转换 → `null` + warning
   - `enum` 不在集合内 → `null` + warning

5. 输出：
   ```java
   outputs = { "params": {...}, "place": "汶川", "magnitude": 7.8, ... }
   ```
   同时 `vars.putAlias` 不自动写（避免污染全局），仅靠 `nodeId.place` 命名空间。

**校验器**：`params` 非空、`name` 唯一且匹配 `[A-Za-z_][A-Za-z0-9_]*`、`type ∈ {string,number,boolean,array,object}`、`input` 非空。

### 6.2 `variable-assigner`（变量赋值）

**配置**

```jsonc
{
  "assignments": [
    { "name": "needEscalate", "value": "{{if1.branch == 'high'}}", "type": "boolean" },
    { "name": "summary",      "value": "{{llm1.text}}",             "type": "string" }
  ]
}
```

**实现**

```java
for (var a : assignments) {
    Object raw = ctx.vars().resolve(a.value);     // 支持裸值 / 变量
    ctx.vars().putAlias(a.name, coerce(raw, a.type));
    outs.put(a.name, coerced);
}
```

零新增底层能力——[WorkflowVariables.putAlias()](file:///e:/GeoAgent/mag-stack/mag-v2/backend/mag-module-agent/src/main/java/org/mag/agent/workflow/WorkflowVariables.java#L47-L57) 已存在。

**必须文档化的语义**：`global` 是共享 `ConcurrentHashMap`，同一波次内并行节点写入**顺序不确定**。
→ 校验器增加 `warning`：若两个「无依赖关系」的节点写同一别名，提示「并行赋值顺序不确定」。
→ 文档明确：变量赋值**只保证对下游可见**，不保证同波次内其他节点可见。

### 6.3 前端

- `parameter-extractor`：输入变量、抽取指令、模型选择（复用 llm 节点的模型下拉）、参数表格（名称/类型/描述/必填/枚举）
- `variable-assigner`：变量名/取值/类型 三列表格，取值列支持变量插入
- 二者 group 均为「逻辑」

### 6.4 验收标准

| # | 用例 | 期望 |
|---|---|---|
| E1 | 文本含「汶川 7.8 级」 | `place=汶川`、`magnitude=7.8` |
| E2 | 文本缺失震级 | `magnitude=null`，其余正常，运行 SUCCEEDED |
| E3 | 模型返回 Markdown 代码块 | 正确剥离并解析 |
| E4 | 模型返回非 JSON | 重试一次；仍失败则 FAILED + 明确错误 |
| E5 | 枚举值不在集合 | 该字段 `null` + trace warning |
| F1 | 赋值 `flag = {{h1.status}}`（boolean） | 下游 `{{flag}}` 渲染为 `true/false` |
| F2 | 赋值链 A→B→C 串行 | 逐个正确传递 |
| F3 | 两个并行节点写同一别名 | 保存时产生 warning |

---

## 7. P5 人工介入

### 7.1 分两步交付

| | P5a 内存阻塞 | P5b 持久化续跑 |
|---|---|---|
| 实现 | `CompletableFuture` 等待，`approve` 唤醒 | `resume_state` 落库，重启后从断点续跑 |
| 工期 | 小 | 大 |
| 重启 | 丢 | 保留 |
| SSE | 受 600s 限制，**必须改异步运行** | 天然适配异步 |
| 结论 | 先做，快速可用 | 业务需要「跨天审批」时再做 |

### 7.2 节点定义

```jsonc
{
  "id": "approve1",
  "type": "human-approval",
  "name": "发布审批",
  "config": {
    "mode": "both",                    // approve（仅通过/驳回）| form（仅表单）| both
    "title": "确认发布内容",
    "description": "请核对生成的地震速报后提交",
    "assignees": ["user:1", "role:admin"],
    "formSchema": [
      { "key": "comment", "label": "备注", "type": "textarea", "required": false, "maxLength": 500 }
    ],
    "timeoutMs": 86400000,
    "onTimeout": "reject"              // reject | approve
  }
}
```

输出：

```java
{ "approved": true, "form": {"comment": "ok"}, "operatorId": 1, "operatedAt": "..." }
```

分支（`branch`）：`approved` / `rejected` / `timeout` → `branchesOf()` 需新增处理。

### 7.3 DDL

`V9__llm_workflow_pause.sql`：

```sql
CREATE TABLE IF NOT EXISTS mag_llm_workflow_pause (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    run_id       VARCHAR(128) NOT NULL,
    node_id      VARCHAR(64)  NOT NULL,
    workflow_key VARCHAR(64)  NOT NULL,
    tenant_id    BIGINT       NULL,
    status       VARCHAR(16)  NOT NULL DEFAULT 'PENDING',  -- PENDING/APPROVED/REJECTED/TIMEOUT/CANCELLED
    title        VARCHAR(256) NULL,
    description  VARCHAR(1024) NULL,
    form_schema  LONGTEXT     NULL,
    form_data    LONGTEXT     NULL,
    operator_id  BIGINT       NULL,
    operated_at  DATETIME(3)  NULL,
    expires_at   DATETIME(3)  NULL,
    created_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_pause_run_node (run_id, node_id),
    KEY idx_pause_status_tenant (status, tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

`V10__llm_workflow_resume.sql`（P5b）：

```sql
ALTER TABLE mag_llm_workflow_run
    ADD COLUMN resume_state MEDIUMTEXT NULL COMMENT '暂停时的执行快照（executed/skipped/activeEdges/vars）',
    ADD COLUMN paused_at    DATETIME(3) NULL,
    ADD COLUMN paused_node  VARCHAR(64) NULL;
ALTER TABLE mag_llm_workflow_run
    MODIFY COLUMN status VARCHAR(16) NOT NULL DEFAULT 'RUNNING'
    COMMENT 'RUNNING/SUCCEEDED/FAILED/CANCELLED/PAUSED';
```

### 7.4 执行与恢复

**P5a**

```java
HumanTaskRegistry.pending.put(key(runId, nodeId), new CompletableFuture<>());
pause 落库（status=PENDING）
emit("node_waiting_approval", {runId, nodeId, title, formSchema})
NodeResult r = future.get(timeoutMs, MILLIS);     // 超时 → 按 onTimeout 处理
```

`POST /mag/workflow/runs/{runId}/nodes/{nodeId}/approve`
`{ "approved": true, "form": {...}, "comment": "..." }`
→ 更新 pause 表 → `future.complete(...)`。

**P5b**

`execute()` 增加重载：

```java
public ExecResult execute(String graphJson, Map<String,Object> inputVars, String runId,
                          Long tenantId, Long userId, Consumer<Map<String,Object>> events,
                          ResumeState seed)
```

`ResumeState` 内容：

```json
{
  "executed": ["s1","n1"],
  "skipped": [],
  "activeEdges": ["s1->n1#always"],
  "vars": { "global": {...}, "nodes": { "n1": {...} } },
  "pendingNodeId": "approve1"
}
```

恢复流程：`WorkflowVariables.restore(vars)` → 把 `pendingNodeId` 标记为已执行并写入人工结果 → 从下一波次继续。
→ 这要求 `WorkflowVariables` 增加 `snapshotToJson()` / `restore(JsonNode)`（内部结构是 `Map<String,Object>`，天然可序列化）。

### 7.5 运行模式改造（关键）

现有 `POST /mag/workflow/{key}/run/stream` 是 SSE，链路超时会在 600s 断开，**不适合跨小时的人工审批**。

必须新增异步运行：

```
POST /mag/workflow/{key}/run/async   → { runId }        （立即返回）
GET  /mag/workflow/runs/{runId}      → 状态 + trace    （轮询，已有）
GET  /mag/workflow/approvals/pending → 待办列表        （新）
```

前端：点「运行」时，若图中存在 `human-approval` 节点 → 自动走 async 模式 + 轮询（2s 间隔，指数退避到 10s）。

### 7.6 前端

- **节点**：`human-approval`，group「交互」，icon「⏸」，卡片在等待态显示琥珀色边框 + 「等待审批」徽标
- **配置面板**：模式、标题、描述、审批人（首版用 `userId` / 角色字符串，暂不接入组织架构选择器）、表单字段设计器（预设 5 种：`input` / `textarea` / `select` / `number` / `switch`）、超时策略
- **审批中心**：`/agent/workflow/approvals`
  - 列表：标题 / 工作流名 / 发起人 / 创建时间 / 到期时间
  - 详情抽屉：运行上下文（上游节点输出摘要）+ 表单 + 通过/驳回按钮 + 备注
  - 操作后 toast「已提交」，列表自动刷新
- **运行详情**：trace 树中出现 `WAITING_APPROVAL` 状态节点，可跳转审批

### 7.7 验收标准

| # | 用例 | 期望 |
|---|---|---|
| G1 | 运行到审批节点 | 状态 `PAUSED`，审批中心出现待办 |
| G2 | 点「通过」 | 运行继续，下游按 `approved` 分支走 |
| G3 | 点「驳回」 | 走 `rejected` 分支；无该分支时流程正常结束 |
| G4 | 提交表单字段 | 下游 `{{approve1.form.comment}}` 可取到值 |
| G5 | 超过 `timeoutMs` | 按 `onTimeout` 处理，pause 记录 `TIMEOUT` |
| G6 | 等待中取消运行 | pause 置 `CANCELLED`，`future` 中断，trace 正确 |
| G7 | （P5b）等待中重启服务 | 重启后从断点续跑，不重复执行上游节点 |
| G8 | 非授权用户访问审批 | 403 |
| G9 | 同一运行重复 approve | 幂等，第二次返回 409 或直接忽略 |

---

## 8. 排期与依赖

```
P0 横切改造（WorkflowCanvas 抽取 + 类型枚举 + runGraph 抽取 + vars.fork）
 │   硬前置，所有阶段依赖
 ├── P1 循环/迭代 ────────────── 依赖 P0 + iterationPool + NodeBudget + 子图校验
 ├── P3 文档提取器 ──────────── 依赖 P0，独立可并行
 ├── P4 参数提取/变量赋值 ───── 依赖 P0，纯后端 + 配置面板，可与 P1 并行
 ├── P2 代码执行 ────────────── 依赖 P0 + 新 sidecar + 运维放行（cap/network）
 └── P5 人工介入 ────────────── 依赖 P0 + DDL + 异步运行改造 + 审批中心页面
```

**建议执行顺序**（按收益/成本比）：

1. **P0**（不可跳过）
2. **P4**（成本最低，1 个前端表单 + 2 个执行器，当天可验收）
3. **P3**（后端有 Tika 现成，1 个端点 + 1 个执行器）
4. **P1**（工作量最大，但解锁最多场景）
5. **P2**（需要运维配合，可独立推进）
6. **P5**（需 DDL + 运行模式改造，最后做）

> 用户给定优先级为 P1 → P2 → P3 → P4 → P5。若严格按此执行，P1 之后可插入 P4/P3 以缩短首个可用版本；P2 的运维依赖可并行推进，不阻塞主线。

---

## 9. 配置项汇总

```yaml
mag:
  workflow:
    node-timeout-ms: 120000            # 现有
    container-timeout-ms: 600000       # 新增：容器节点默认超时
    max-nodes-per-run: 200             # 由常量改为配置
    max-iteration-concurrency: 8       # 新增：迭代并发上限
    max-loop-iterations: 100           # 新增
    max-subgraph-depth: 2              # 新增：嵌套深度限制
    code:
      enabled: false                   # 默认关闭
      endpoint: http://mag-code-runner:8099
      key: ${MAG_CODE_RUNNER_KEY:}
      isolation: nsjail                # nsjail | process
      timeout-ms: 30000
      max-output-bytes: 1048576
    document:
      endpoint: http://mag-knowledge-service:8084
      max-bytes: 20971520
      timeout-ms: 60000
    human:
      enabled: false
      default-timeout-ms: 86400000
      max-pending-per-tenant: 100
```

---

## 10. 附录：改动文件清单

### 后端新增

```
workflow/node/ContainerNodeExecutor.java          # 容器节点 SPI（含 SubGraphInvoker）
workflow/node/impl/IterationNodeExecutor.java
workflow/node/impl/LoopNodeExecutor.java
workflow/node/impl/CodeNodeExecutor.java
workflow/CodeRunnerClient.java
workflow/DocumentParseClient.java
workflow/node/impl/DocumentExtractorNodeExecutor.java
workflow/node/impl/ParameterExtractorNodeExecutor.java
workflow/node/impl/VariableAssignerNodeExecutor.java
workflow/node/impl/HumanApprovalNodeExecutor.java
workflow/HumanTaskRegistry.java
workflow/WorkflowRunAsyncService.java              # P5 异步运行
```

### 后端修改

```
WorkflowGraphValidator.java     # SUPPORTED_TYPES / validateConfig / validateSubGraph / 变量作用域
WorkflowVariables.java          # fork() / putLocal() / snapshotToJson() / restore()
MagLlmWorkflowExecutor.java     # runGraph() 抽取 / SubGraphInvoker / NodeBudget / iterationPool
WorkflowRunRegistry.java        # runId 前缀取消
MagLlmWorkflowController.java   # /run/async、/approvals、/pause/approve
MagKnowledgeController.java     # POST /knowledge/v1/parse
```

### 前端修改

```
api/mag/workflow.ts                     # WorkflowNodeType + 新 API
views/workflow/index.vue                # NODE_META / branchesOf / outputKeysOf / 配置面板 6 段
views/workflow/components/WorkflowCanvas.vue   # 新增（P0 抽取）
views/workflow/components/SubGraphDialog.vue   # 新增（P1）
views/workflow/ApprovalsView.vue               # 新增（P5）
```

### 数据库

```
V9__llm_workflow_pause.sql
V10__llm_workflow_resume.sql
```

### 部署

```
script/docker/code-runner/                    # 新增 sidecar 镜像
script/docker/docker-compose.mag-stack.yml    # 新增 mag-code-runner + mag-internal 网络
```
