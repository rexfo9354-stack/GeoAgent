package org.mag.agentsvc.knowledge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 忠实度的核心场景：引用编号合法 ≠ 内容被支持。
 * 尤其是数字幻觉（片段写 30 天、答案写 7 天）必须判 UNSUPPORTED，
 * 这是 citation guard 完全看不出来的一类错误。
 */
class MagFaithfulnessJudgeTest {

    private static final List<MagCitationContext.Cite> CITES = List.of(
        new MagCitationContext.Cite(1, "地磁探测作业规范", "gnss-ops.md",
            "设备开机后需静置 30 分钟，待传感器温度稳定后开始校准。校准周期为每 90 天一次。"),
        new MagCitationContext.Cite(2, "日变站说明", "variometer.md",
            "日变站用于记录地磁场日变化，磁暴期间应暂停野外作业并加强观测。")
    );

    private MagFaithfulnessJudge judge() {
        MagFaithfulnessJudge j = new MagFaithfulnessJudge(new StaticListableBeanFactory().getBeanProvider(dev.langchain4j.model.chat.ChatModel.class));
        ReflectionTestUtils.setField(j, "enabled", true);
        ReflectionTestUtils.setField(j, "mode", "heuristic");
        ReflectionTestUtils.setField(j, "supportThreshold", 0.55d);
        ReflectionTestUtils.setField(j, "partialThreshold", 0.30d);
        ReflectionTestUtils.setField(j, "minSupportRate", 0.70d);
        return j;
    }

    @Test
    void supportedWhenNumbersAndContentMatch() {
        var r = judge().judge("设备开机后需静置 30 分钟再校准【引用:1】。", CITES);
        assertEquals(1, r.claimCount());
        assertEquals(1, r.supported());
        assertEquals("OK", r.verdict());
    }

    @Test
    void unsupportedWhenNumberContradictsSource() {
        // 片段写 30 分钟，答案写 7 分钟 —— 编号完全合法，但内容是幻觉
        var r = judge().judge("设备开机后需静置 7 分钟再校准【引用:1】。", CITES);
        assertEquals(1, r.unsupported());
        assertEquals("LOW_FAITHFULNESS", r.verdict());
        assertTrue(r.claims().get(0).reason().contains("7"));
    }

    @Test
    void uncitedClaimIsCountedSeparately() {
        var r = judge().judge("设备需要每周做一次全面维护。", CITES);
        assertEquals(1, r.uncited());
        assertEquals(0, r.supported());
        assertEquals("LOW_FAITHFULNESS", r.verdict());
    }

    @Test
    void paragraphLevelCitationCoversFollowingSentences() {
        // 段末一个 [1] 覆盖整段：两句都应视为引用了片段 1
        var r = judge().judge("设备开机后需静置 30 分钟。校准周期为每 90 天一次【引用:1】。", CITES);
        assertEquals(2, r.claimCount());
        assertEquals(0, r.uncited(), "段内后续句子应继承段末引用");
        assertEquals(2, r.supported());
    }

    @Test
    void illegalRefIsUnsupported() {
        var r = judge().judge("设备开机后需静置 30 分钟【引用:9】。", CITES);
        assertEquals(1, r.unsupported());
        assertTrue(r.claims().get(0).reason().contains("不在本轮片段"));
    }

    @Test
    void reportSerializesForApi() {
        var map = judge().judge("设备开机后需静置 30 分钟再校准【引用:1】。", CITES).toMap();
        assertEquals(1, map.get("claimCount"));
        assertEquals("OK", map.get("verdict"));
        assertTrue(map.get("claims") instanceof List);
    }

    @Test
    void mixedAnswerProducesPartialSupportRate() {
        var r = judge().judge(
            "设备开机后需静置 30 分钟再校准【引用:1】。\n\n设备支持远程升级。", CITES);
        assertEquals(2, r.claimCount());
        assertEquals(1, r.supported());
        assertEquals(1, r.uncited(), "第二段没有引用，不能借用上一段的引用");
    }

    @Test
    void trailingReferenceBlockFeedsPrecedingClaim() {
        // 模型常见写法：结论在上、引用单独一行写在最后
        String answer = "设备开机后需要静置 30 分钟，待磁通门温度稳定后再执行校准。\n\n[1] 【地磁探测作业规范】";
        var r = judge().judge(answer, CITES);
        assertEquals(1, r.claimCount(), "引用列表行本身不算断言");
        assertEquals(0, r.uncited(), "末尾的 [1] 应回填给上面的结论句");
        assertEquals(1, r.supported());
        assertEquals("OK", r.verdict());
    }

    @Test
    void refLineDetectionIgnoresRealSentences() {
        assertTrue(MagClaimSplitter.isRefLine("[1] 【地磁探测作业规范】"));
        assertTrue(MagClaimSplitter.isRefLine("参考：地磁探测作业规范"));
        // 以 [1] 开头的长句仍是断言，不能被当成引用块丢掉
        assertEquals(false, MagClaimSplitter.isRefLine("[1] 中提到的 30 分钟静置时间适用于绝大多数磁通门设备，需严格遵守"));
    }
}
