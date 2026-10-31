-- 阶段8：工作流发布为 MCP 工具（对标 Dify Publish MCP）
ALTER TABLE mag_llm_workflow
    ADD COLUMN published TINYINT(1) NOT NULL DEFAULT 0 AFTER status;
