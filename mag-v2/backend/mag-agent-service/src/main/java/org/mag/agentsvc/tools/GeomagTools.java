package org.mag.agentsvc.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.mag.agentsvc.client.MagPpigrfClient;
import org.mag.agentsvc.dialog.MagDialogStateMachine;
import org.mag.agentsvc.service.MagAgentBudgetService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * IGRF 参考场 → LangChain4j @Tool（marketplace/tools/ppigrf-reference）。
 * 只读；结果为模型参考场，禁止表述为设备实测。
 */
@Component
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class GeomagTools {

    private final MagPpigrfClient ppigrf;
    private final ObjectProvider<MagDialogStateMachine> dialogProvider;
    private final MagAgentBudgetService budget;

    public GeomagTools(MagPpigrfClient ppigrf,
                       ObjectProvider<MagDialogStateMachine> dialogProvider,
                       MagAgentBudgetService budget) {
        this.ppigrf = ppigrf;
        this.dialogProvider = dialogProvider;
        this.budget = budget;
    }

    @Tool("""
        查询地球主磁场 IGRF 参考场（非设备实测）。
        输入经度、纬度、海拔米、可选 ISO 时间，返回东/北/天分量(nT)、总场、磁偏角、磁倾角。
        用于导航参考、残差解释；禁止把结果说成现场磁力仪读数。
        """)
    public Map<String, Object> geomagReferenceField(
        @P("经度，东经为正，[-180,180]") double lon,
        @P("纬度，北纬为正，[-90,90]") double lat,
        @P("海拔高度，米；地面填 0") double altM,
        @P("UTC 时间 ISO-8601，可空表示当前时刻") String timeIso
    ) {
        Map<String, Object> result = ppigrf.point(lon, lat, altM, timeIso);
        notifyTool("geomagReferenceField", Map.of("lon", lon, "lat", lat, "altM", altM));
        return result;
    }

    @Tool("""
        导出矩形范围 IGRF 参考场网格，供 Cesium/专题图渲染。
        返回 GeoJSON 或下载提示；单元格数受服务端上限约束。
        不要在对话里逐点朗读网格，只摘要 stats 并给出格式/范围。
        """)
    public Map<String, Object> geomagGridExport(
        @P("西边界经度") double west,
        @P("南边界纬度") double south,
        @P("东边界经度") double east,
        @P("北边界纬度") double north,
        @P("海拔米") double altM,
        @P("UTC ISO-8601，可空") String timeIso,
        @P("网格步长（度），如 0.05；可填 0 使用默认") double stepDeg,
        @P("导出格式：geojson 或 czml 或 json") String format,
        @P("场分量：fNt|declDeg|inclDeg|beNt|bnNt|buNt") String field
    ) {
        double step = stepDeg > 0 ? stepDeg : 0.05;
        Map<String, Object> result = ppigrf.grid(west, south, east, north, altM, timeIso, step, format, field);
        notifyTool("geomagGridExport", Map.of(
            "west", west, "south", south, "east", east, "north", north, "stepDeg", step));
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
