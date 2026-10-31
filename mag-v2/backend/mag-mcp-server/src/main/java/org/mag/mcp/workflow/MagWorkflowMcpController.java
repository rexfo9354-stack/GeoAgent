package org.mag.mcp.workflow;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 工作流 MCP 工具目录的手动刷新（发布后即时生效，免等定时轮询）。
 */
@RestController
@RequiredArgsConstructor
public class MagWorkflowMcpController {

    private final MagWorkflowToolRegistrar registrar;

    @PostMapping("/mcp-workflows/reload")
    public Map<String, Object> reload() {
        return registrar.refresh();
    }
}
