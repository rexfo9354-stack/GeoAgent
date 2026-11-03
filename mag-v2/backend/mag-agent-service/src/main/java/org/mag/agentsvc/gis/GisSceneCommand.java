package org.mag.agentsvc.gis;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 规范化后的受控命令：command 为白名单枚举，payload 仅含白名单字段（Map&lt;String,Object&gt;）。
 * toMap() 输出前端约定的 {"command":"...","payload":{...}} 结构，前端桥接器据此二次校验后再执行。
 */
public record GisSceneCommand(GisSceneCommandType command, Map<String, Object> payload) {

    public Map<String, Object> toMap() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("command", command.name());
        out.put("payload", payload == null ? Map.of() : payload);
        return out;
    }
}
