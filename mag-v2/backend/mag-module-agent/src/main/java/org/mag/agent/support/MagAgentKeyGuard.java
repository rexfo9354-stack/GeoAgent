package org.mag.agent.support;

import org.mag.common.core.StringUtils;
import org.mag.common.core.exception.ServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Agent 工具键校验：fail-closed（未配置密钥则拒绝全部工具调用）。
 */
@Component
public class MagAgentKeyGuard {

    @Value("${mag.agent.tool-key:}")
    private String toolKey;

    public void require(String provided) {
        if (StringUtils.isBlank(toolKey)) {
            throw new ServiceException("Agent 工具面未启用（MAG_AGENT_TOOL_KEY 未配置）");
        }
        if (StringUtils.isBlank(provided) || !toolKey.equals(provided)) {
            throw new ServiceException("invalid agent tool key");
        }
    }
}
