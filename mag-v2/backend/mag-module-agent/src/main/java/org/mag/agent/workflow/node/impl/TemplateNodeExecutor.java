package org.mag.agent.workflow.node.impl;

import org.mag.agent.workflow.node.WorkflowNodeExecutor;
import org.mag.common.core.exception.ServiceException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 模板转换节点：把上游变量按模板拼装为文本（Jinja 子集：仅 {{变量}} 插值）。
 * 输出：output、text。
 */
@Component
public class TemplateNodeExecutor implements WorkflowNodeExecutor {

    @Override
    public String type() {
        return "template";
    }

    @Override
    public NodeResult execute(NodeContext ctx) {
        String template = ctx.text("template");
        if (template.isBlank()) {
            throw new ServiceException("模板转换节点 template 不能为空");
        }
        String output = ctx.vars().render(template);

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("output", output);
        outputs.put("text", output);

        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("template", template);
        return new NodeResult(outputs, null, trace);
    }
}
