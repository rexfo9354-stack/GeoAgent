package org.mag.agentsvc.knowledge;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MagCitationGuardTest {

    private MagCitationGuard guard;

    @BeforeEach
    void setUp() {
        guard = new MagCitationGuard();
        ReflectionTestUtils.setField(guard, "enabled", true);
        // 与生产默认值对齐：未检索却写引用编号时硬拦
        ReflectionTestUtils.setField(guard, "blockHallucinatedRefs", true);
        MagCitationContext.clear();
    }

    @AfterEach
    void tearDown() {
        MagCitationContext.clear();
    }

    private static List<MagCitationContext.Cite> cites(int n) {
        return java.util.stream.IntStream.rangeClosed(1, n)
            .mapToObj(i -> new MagCitationContext.Cite(i, "规范" + i, "src-" + i, "片段正文" + i))
            .toList();
    }

    @Test
    void extractRefsSupportsAllDocumentedForms() {
        Set<Integer> refs = MagCitationGuard.extractRefs("见 [1]，另见【引用:2】，依据[3]；[12] 也合法");
        assertEquals(Set.of(1, 2, 3, 12), refs);
    }

    @Test
    void blocksAnswerWithoutAnyReference() {
        long w = MagCitationContext.beginRequest();
        MagCitationContext.set(cites(3));
        String blocked = guard.validateOrBlock("设备需要每 30 天校准一次。", w);
        assertNotNull(blocked);
        assertTrue(blocked.contains("引用校验未通过"));
        assertTrue(blocked.contains("规范1"), "拦截文案应给出可引用片段供重答");
    }

    @Test
    void blocksIllegalReferenceIndex() {
        long w = MagCitationContext.beginRequest();
        MagCitationContext.set(cites(2));
        String blocked = guard.validateOrBlock("结论见 [5]。", w);
        assertNotNull(blocked);
        assertTrue(blocked.contains("引用编号无效"));
        assertTrue(blocked.contains("[5]"));
    }

    @Test
    void passesAnswerWithLegalReferences() {
        long w = MagCitationContext.beginRequest();
        MagCitationContext.set(cites(3));
        assertNull(guard.validateOrBlock("设备每 30 天校准一次【引用:2】。", w));
        // cites 已被本次认领消费；再校验时拿不到片段 —— 也因此不会复用上一批编号。
        // 此时若还写编号，会被"凭空引用"规则拦下（同一请求只会认领一次，这里只是确认语义边界）。
        assertNull(guard.validateOrBlock("另一段不含编号的回答。", w));
        assertNotNull(guard.validateOrBlock("另一段仍写 [1] 的回答。", w));
    }

    @Test
    void passesWhenNoKnowledgeHitThisTurn() {
        long w = MagCitationContext.beginRequest();
        assertNull(guard.validateOrBlock("普通闲聊回答，没有引用。", w));
    }

    @Test
    void staleCitesDoNotBlockOrLeak() {
        // 上一请求残留了带内容的片段，本请求没检索 → 不能拦截，更不能把旧片段回显出来
        MagCitationContext.set(cites(2));
        long w = System.nanoTime() + java.util.concurrent.TimeUnit.MICROSECONDS.toNanos(1);
        assertNull(guard.validateOrBlock("本请求与知识库无关的回答。", w));
    }

    @Test
    void blocksHallucinatedRefsWhenNothingRetrieved() {
        // 本轮没有任何命中，模型却写了 [1]（照着提示词编的）—— 必须拦，否则"看起来有依据"
        ReflectionTestUtils.setField(guard, "blockHallucinatedRefs", true);
        long w = MagCitationContext.beginRequest();
        String blocked = guard.validateOrBlock("设备每 30 天校准一次【引用:1】。", w);
        assertNotNull(blocked);
        assertTrue(blocked.contains("凭空引用"));
    }

    @Test
    void allowsPlainAnswerWithoutRefsWhenNothingRetrieved() {
        ReflectionTestUtils.setField(guard, "blockHallucinatedRefs", true);
        long w = MagCitationContext.beginRequest();
        assertNull(guard.validateOrBlock("你好，我可以帮你查设备状态。", w));
    }

    @Test
    void hallucinatedRefGuardCanBeDisabled() {
        ReflectionTestUtils.setField(guard, "blockHallucinatedRefs", false);
        long w = MagCitationContext.beginRequest();
        assertNull(guard.validateOrBlock("设备每 30 天校准一次【引用:1】。", w));
    }

    @Test
    void disabledSwitchSkipsValidation() {
        ReflectionTestUtils.setField(guard, "enabled", false);
        long w = MagCitationContext.beginRequest();
        MagCitationContext.set(cites(1));
        assertNull(guard.validateOrBlock("无引用的回答。", w));
    }
}
