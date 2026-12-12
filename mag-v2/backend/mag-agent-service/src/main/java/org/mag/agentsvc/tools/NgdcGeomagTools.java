package org.mag.agentsvc.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.mag.agentsvc.client.NoaaNgdcClient;
import org.mag.agentsvc.dialog.MagDialogStateMachine;
import org.mag.agentsvc.service.MagAgentBudgetService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * NOAA NGDC 计算器 → LangChain4j @Tool（marketplace/tools/noaa-ngdc）。
 * 只读官方参考场。EMM 不在此端点。
 */
@Component
@ConditionalOnProperty(name = "mag.agent.ai.enabled", havingValue = "true")
public class NgdcGeomagTools {

    private final NoaaNgdcClient ngdc;
    private final ObjectProvider<MagDialogStateMachine> dialogProvider;
    private final MagAgentBudgetService budget;

    public NgdcGeomagTools(NoaaNgdcClient ngdc,
                           ObjectProvider<MagDialogStateMachine> dialogProvider,
                           MagAgentBudgetService budget) {
        this.ngdc = ngdc;
        this.dialogProvider = dialogProvider;
        this.budget = budget;
    }

    @Tool("""
        调用 NOAA NGDC 官方地磁计算器，计算单点参考场。
        model 取 WMM、IGRF 或 WMMHR。返回偏角、倾角、强度和分量，是模型值不是磁力仪实测。
        不要用本工具冒充 EMM 地壳场。年份可空，空则由 NOAA 用当前日期。
        数字必须来自工具返回。
        """)
    public Map<String, Object> ngdcMagneticField(
        @P("纬度，北纬为正，[-90,90]") double lat,
        @P("经度，东经为正，[-180,180]") double lon,
        @P("模型：WMM、IGRF 或 WMMHR；可空默认 WMM") String model,
        @P("椭球高，千米；地面填 0") double elevationKm,
        @P("年，可填 0 表示不指定") int year,
        @P("月 1-12，可填 0 表示不指定") int month,
        @P("日 1-31，可填 0 表示不指定") int day
    ) {
        Map<String, Object> result = ngdc.field(
            lat, lon, model, elevationKm,
            year > 0 ? year : null,
            month > 0 ? month : null,
            day > 0 ? day : null);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("lat", lat);
        detail.put("lon", lon);
        detail.put("model", model == null ? "" : model);
        notifyTool("ngdcMagneticField", detail);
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
