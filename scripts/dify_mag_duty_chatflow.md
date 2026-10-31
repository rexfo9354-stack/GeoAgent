# MAG 晨间值班 Chatflow

已导入 Dify 应用：**MAG晨间值班问询**  
App ID：`79782d70-6f8d-4019-a6e5-caaf79cc7dba`  
DSL：`scripts/mag_duty_chatflow.yml`（可再导入）

## 编排

正式开放提问以 **MAG `/pp/agent-chat`** 为主（结构化意图 JSON → 工具/澄清/Dify）。  
本 Chatflow 为 Dify 公开页演示，关键词代码分流与 MAG 意图对齐。

```
用户输入 → 代码意图分流 → IF/ELSE
  ├ knowledge      → 知识检索 → LLM → 直接回复
  ├ device         → HTTP devices → LLM → 直接回复
  ├ mission        → HTTP missions → LLM → 直接回复
  ├ mission_detail → HTTP mission/{id} → LLM → 直接回复
  ├ dispatch       → 固定文案（引导 /pp/tasks，不下发）
  └ other          → LLM 引导 → 直接回复
```

MAG 意图枚举：`device.list | mission.list | mission.get | overview | knowledge | dispatch | clarify | unsupported`  
可选启用 `MAG_AGENT_LLM_ENABLED=true`（Ollama OpenAI 兼容）做同结构 intent-json。

知识库：`54b4261d-0ee3-43a7-a707-0c72f543fec1`（磁扰日重构论文库）  
模型：Ollama `qwen3.5:9b`  
业务 API：`http://host.docker.internal:8083/mag/agent/tools/*`  
Header：`X-Mag-Agent-Key` ← 环境变量 `MAG_AGENT_TOOL_KEY`

## 你需要完成的 3 步

1. 打开 http://127.0.0.1:3080 → 工作室 → **MAG晨间值班问询**  
2. **环境变量** 中填写 `MAG_AGENT_TOOL_KEY` = mag-stack `script/docker/.env` 里同名值（secret）  
3. 右上角 **发布** → **API 访问** 创建 Key → 写入 mag-stack：

```env
MAG_AGENT_DIFY_API_KEY=app-xxxx
```

然后重建 `mag-server`，在 `/pp/agent-chat` 用建议问句验收。

## 建议验收问句

- 现在有哪些终端/设备？
- 最近飞行任务什么状态？
- 磁扰日地磁数据重构常用哪些方法？
- 帮我下发任务 12（应只引导，不执行）
