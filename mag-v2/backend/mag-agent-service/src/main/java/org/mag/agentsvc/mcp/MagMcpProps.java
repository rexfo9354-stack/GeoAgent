package org.mag.agentsvc.mcp;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * MCP Client 配置（mag.agent.mcp）：接入 mag-mcp-server 的 Streamable HTTP 端点。
 * 默认关闭，避免老部署无 MCP 容器时启动受连累。
 */
@Data
@Component
@ConfigurationProperties(prefix = "mag.agent.mcp")
public class MagMcpProps {

    /** 总开关；false 时不建连、诊断接口返回空清单 */
    private boolean enabled = false;

    /** 外部 MCP Server 列表 */
    private List<Server> servers = new ArrayList<>();

    /** 建连/握手超时（毫秒） */
    private int connectTimeoutMs = 5000;

    /** 工具调用读超时（毫秒）；MCP 工具可能回源 mag-server 查库，需放宽 */
    private int readTimeoutMs = 60000;

    /** 单台 server 失败是否连带工具装配失败；默认否，保持可用性优先 */
    private boolean failIfOneServerFails = false;

    /**
     * MCP URL 主机白名单（逗号分隔，支持子域）。
     * 空 = fail-closed（拒绝一切登记/连接）；生产应显式列出 mag-mcp-server 等。
     */
    private String allowedHosts = "";

    @Data
    public static class Server {
        /** 客户端标识（DefaultMcpClient.key 必填，用于工具归属诊断） */
        private String name;
        /** MCP 端点，形如 http://mag-mcp-server:8090/mcp */
        private String url;
        /** 单台开关 */
        private boolean enabled = true;
        /** 可选工具白名单；空 = 该 server 全部工具 */
        private List<String> toolNames;
    }
}
