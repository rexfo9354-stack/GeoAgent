package org.mag.agentsvc.gis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本轮对话里工具产出的受控场景命令。
 * 同步链路与流式收尾若落在同一执行线程，{@link #claim()} 能取回命令；取走后即清空。
 */
public final class GisSceneCommandContext {

    private static final ThreadLocal<List<Map<String, Object>>> TL =
        ThreadLocal.withInitial(ArrayList::new);

    private GisSceneCommandContext() {
    }

    public static void add(Map<String, Object> command) {
        if (command == null || command.get("command") == null) {
            return;
        }
        String key = key(command);
        List<Map<String, Object>> list = TL.get();
        for (Map<String, Object> existing : list) {
            if (key.equals(key(existing))) {
                return;
            }
        }
        list.add(new LinkedHashMap<>(command));
    }

    public static List<Map<String, Object>> claim() {
        List<Map<String, Object>> copy = List.copyOf(TL.get());
        TL.remove();
        return copy;
    }

    public static void clear() {
        TL.remove();
    }

    private static String key(Map<String, Object> command) {
        return command.get("command") + "|" + command.get("payload");
    }
}
