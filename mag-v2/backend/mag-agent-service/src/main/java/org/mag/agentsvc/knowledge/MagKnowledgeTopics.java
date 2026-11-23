package org.mag.agentsvc.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 把专业问句路由到知识集合：IGRF 参考场、地磁异常、标定规程。
 * 未命中主题时不改调用方原来的集合范围。
 */
public final class MagKnowledgeTopics {

    public static final String IGRF = "igrf";
    public static final String ANOMALY = "geomag-anomaly";
    public static final String CALIBRATION = "calibration";

    private MagKnowledgeTopics() {
    }

    public static List<String> collectionsFor(String query, List<String> pinned) {
        Set<String> topics = topics(query);
        if (topics.isEmpty()) {
            return pinned;
        }
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (pinned == null || pinned.isEmpty()) {
            out.add("default");
        } else {
            out.addAll(pinned);
        }
        out.addAll(topics);
        return new ArrayList<>(out);
    }

    static Set<String> topics(String query) {
        LinkedHashSet<String> topics = new LinkedHashSet<>();
        if (query == null || query.isBlank()) {
            return topics;
        }
        String q = query.toLowerCase(Locale.ROOT);
        if (contains(q, "igrf", "wmm", "参考场", "国际地磁")) {
            topics.add(IGRF);
        }
        if (contains(q, "地磁异常", "磁异常", "地壳磁", "异常场")) {
            topics.add(ANOMALY);
        }
        if (contains(q, "标定", "校准", "规程", "比测")) {
            topics.add(CALIBRATION);
        }
        return topics;
    }

    private static boolean contains(String text, String... keys) {
        for (String key : keys) {
            if (text.contains(key.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}
