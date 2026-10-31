package org.mag.mcp.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.server.transport.WebMvcStatelessServerTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * 工作流发布端点：POST /mcp/workflows。
 * 工具由 {@link org.mag.mcp.workflow.MagWorkflowToolRegistrar} 按平台已发布目录动态注册。
 */
@Configuration
@EnableScheduling
public class MagWorkflowMcpConfig {

    @Bean("magWorkflowMcpTransport")
    public WebMvcStatelessServerTransport magWorkflowMcpTransport(ObjectMapper objectMapper) {
        return WebMvcStatelessServerTransport.builder()
            .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
            .messageEndpoint("/mcp/workflows")
            .build();
    }

    @Bean
    public RouterFunction<ServerResponse> magWorkflowMcpRouter(
        @Qualifier("magWorkflowMcpTransport") WebMvcStatelessServerTransport transport) {
        return transport.getRouterFunction();
    }

    @Bean("magWorkflowMcpServer")
    public McpStatelessSyncServer magWorkflowMcpServer(
        @Qualifier("magWorkflowMcpTransport") WebMvcStatelessServerTransport transport) {
        return McpServer.sync(transport)
            .serverInfo("mag-workflows", "1.0.0")
            .instructions("MAG 平台已发布工作流。工具名 workflow_<key>，参数按 inputSchema 传入；返回工作流运行结果。")
            .immediateExecution(true)
            .strictToolNameValidation(true)
            .capabilities(McpSchema.ServerCapabilities.builder().tools(true).build())
            .build();
    }
}
