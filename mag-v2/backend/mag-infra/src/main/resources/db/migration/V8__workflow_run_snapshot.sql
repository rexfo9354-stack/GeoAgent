-- 阶段6 生产级：运行记录保存图快照（工作流后续被修改仍可复现本次执行）
ALTER TABLE mag_llm_workflow_run
    ADD COLUMN graph_json MEDIUMTEXT NULL AFTER node_trace;
