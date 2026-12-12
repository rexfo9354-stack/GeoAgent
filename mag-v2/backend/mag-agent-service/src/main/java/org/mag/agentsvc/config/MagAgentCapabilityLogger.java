package org.mag.agentsvc.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agentsvc.mcp.MagMcpToolRegistry;
import org.mag.agentsvc.orchestration.MagAiService.MagAssistant;
import org.mag.agentsvc.orchestration.MagAiService.MagStreamAssistant;
import org.mag.agentsvc.orchestration.MagAppAssemblyService;
import org.mag.agentsvc.supervisor.MagSupervisorService;
import org.mag.agentsvc.tools.NgdcGeomagTools;
import org.mag.agentsvc.tools.SpaceWeatherTools;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动时打印编排能力矩阵，避免 mode/ai.enabled 默认值与实际装配不一致时「以为开了其实没装 bean」。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagAgentCapabilityLogger implements ApplicationRunner {

    private final ObjectProvider<MagAssistant> assistant;
    private final ObjectProvider<MagStreamAssistant> streamAssistant;
    private final ObjectProvider<MagAppAssemblyService> appAssembly;
    private final ObjectProvider<MagSupervisorService> supervisor;
    private final ObjectProvider<MagMcpToolRegistry> mcp;
    private final ObjectProvider<NgdcGeomagTools> ngdc;
    private final ObjectProvider<SpaceWeatherTools> swpc;

    @Value("${mag.agent.mode:local}")
    private String mode;

    @Value("${mag.agent.ai.enabled:false}")
    private boolean aiEnabled;

    @Value("${mag.agent.ai.stream-enabled:true}")
    private boolean streamEnabled;

    @Value("${mag.agent.ai.gateway-url:}")
    private String gatewayUrl;

    @Value("${mag.agent.mcp.enabled:false}")
    private boolean mcpEnabled;

    @Override
    public void run(ApplicationArguments args) {
        boolean hasGw = gatewayUrl != null && !gatewayUrl.isBlank();
        log.info("mag-agent capability: mode={} aiEnabled={} streamEnabled={} gateway={} mcpEnabled={} | "
                + "beans: assistant={} stream={} appAssembly={} supervisor={} mcpTools={} ngdc={} swpc={}",
            mode,
            aiEnabled,
            streamEnabled,
            hasGw ? "on" : "off",
            mcpEnabled,
            assistant.getIfAvailable() != null,
            streamAssistant.getIfAvailable() != null,
            appAssembly.getIfAvailable() != null,
            supervisor.getIfAvailable() != null,
            mcp.getIfAvailable() != null && mcp.getIfAvailable().hasTools(),
            ngdc.getIfAvailable() != null,
            swpc.getIfAvailable() != null);
        if ("local".equalsIgnoreCase(mode) && !aiEnabled) {
            log.warn("mag.agent.mode=local 但 mag.agent.ai.enabled=false：本地 AiServices/Supervisor 不会装配，"
                + "chat 将回落 platform 或报未生效。生产请设 MAG_AGENT_AI_ENABLED=true");
        }
        if (!"local".equalsIgnoreCase(mode)) {
            log.warn("mag.agent.mode={}（非 local）：LangChain4j 本地编排关闭，走 platform 灾备链路", mode);
        }
    }
}
