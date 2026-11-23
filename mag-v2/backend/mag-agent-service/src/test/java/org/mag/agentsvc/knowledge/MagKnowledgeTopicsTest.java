package org.mag.agentsvc.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MagKnowledgeTopicsTest {

    @Test
    void routesProfessionalQuestionsOntoTheirCollections() {
        assertEquals(List.of("default", "igrf"), MagKnowledgeTopics.collectionsFor("IGRF 参考场怎么用", null));
        assertEquals(List.of("default", "geomag-anomaly"),
            MagKnowledgeTopics.collectionsFor("这块地磁异常怎么解释", List.of("default")));
        assertEquals(List.of("ops", "calibration"),
            MagKnowledgeTopics.collectionsFor("标定规程要求记录什么", List.of("ops")));
    }

    @Test
    void leavesUnrelatedQueriesOnThePinnedCollections() {
        assertNull(MagKnowledgeTopics.collectionsFor("现在有哪些设备", null));
    }
}
