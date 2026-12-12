package org.mag.agentsvc.tools;

import dev.langchain4j.agent.tool.Tool;
import org.mag.agentsvc.client.NoaaSwpcClient;
import org.mag.agentsvc.dialog.MagDialogStateMachine;
import org.mag.agentsvc.service.MagAgentBudgetService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * NOAA SWPC → LangChain4j @Tool（marketplace/tools/noaa-swpc）。
 * 只读活动指数，禁止表述为地壳磁异常或磁力仪实测。
 */
@Component
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class SpaceWeatherTools {

    private final NoaaSwpcClient swpc;
    private final ObjectProvider<MagDialogStateMachine> dialogProvider;
    private final MagAgentBudgetService budget;

    public SpaceWeatherTools(NoaaSwpcClient swpc,
                             ObjectProvider<MagDialogStateMachine> dialogProvider,
                             MagAgentBudgetService budget) {
        this.swpc = swpc;
        this.dialogProvider = dialogProvider;
        this.budget = budget;
    }

    @Tool("""
        查询 NOAA SWPC 最近行星 K 指数（Kp）。
        Kp 从 0 到 9，大于等于 5 表示磁暴窗口。只用于判断日变或磁暴是否影响作业，
        禁止用来解释地壳磁异常，禁止把指数说成某一点的磁力仪读数。
        数字必须来自工具返回，失败时原样说明 error。
        """)
    public Map<String, Object> swpcPlanetaryKp() {
        Map<String, Object> result = swpc.planetaryKp();
        notifyTool("swpcPlanetaryKp", Map.of());
        return result;
    }

    @Tool("""
        查询 NOAA SWPC 行星 K 指数预报。
        只用于未来数个三小时窗口的活动水平，不是实测总场。
        数字必须来自工具返回。
        """)
    public Map<String, Object> swpcKpForecast() {
        Map<String, Object> result = swpc.kpForecast();
        notifyTool("swpcKpForecast", Map.of());
        return result;
    }

    @Tool("""
        查询 NOAA 空间天气等级（R 射电、S 太阳辐射、G 地磁暴）。
        G 等级描述全球地磁暴，不能解释局部地壳磁异常。
        """)
    public Map<String, Object> swpcNoaaScales() {
        Map<String, Object> result = swpc.scales();
        notifyTool("swpcNoaaScales", Map.of());
        return result;
    }

    private void notifyTool(String name, Map<String, ?> detail) {
        budget.countToolFromContext();
        MagDialogStateMachine dialog = dialogProvider.getIfAvailable();
        if (dialog != null) {
            dialog.onToolExecuted(name, detail);
        }
    }
}
