package org.mag.agentsvc.dialog;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

class MagDialogStateMachineTest {

    @Test
    void classifyDispatchAndCancel() {
        assertEquals(MagDialogIntent.DISPATCH_PREPARE, MagDialogStateMachine.classify("请帮我派发任务 42"));
        assertEquals(MagDialogIntent.CANCEL, MagDialogStateMachine.classify("取消派发"));
        assertEquals(MagDialogIntent.DEVICE_QUERY, MagDialogStateMachine.classify("有哪些在线设备"));
        assertEquals(MagDialogIntent.KNOWLEDGE_QUERY, MagDialogStateMachine.classify("地磁探测原理是什么"));
    }

    @Test
    void clarifyWhenDispatchMissingMissionId() {
        MagDialogStateMachine fsm = machine();
        MagDialogSnapshot snap = fsm.onUserTurn("run-a", "请帮我派发任务");
        assertEquals(MagDialogState.CLARIFY, snap.state());
        assertEquals(MagDialogIntent.DISPATCH_PREPARE, snap.intent());
    }

    @Test
    void prepareDispatchMovesToAwaitingConfirm() {
        MagDialogStateMachine fsm = machine();
        fsm.onUserTurn("run-b", "派发任务 99");
        org.mag.agentsvc.knowledge.MagAgentRequestContext.set(
            new org.mag.agentsvc.knowledge.MagAgentRequestContext.Ctx("run-b", 1L, null));
        try {
            fsm.onToolExecuted("prepareDispatch", Map.of(
                "missionId", 99L,
                "result", Map.of("confirmId", "c-1")));
        } finally {
            org.mag.agentsvc.knowledge.MagAgentRequestContext.clear();
        }
        MagDialogSnapshot snap = fsm.get("run-b");
        assertEquals(MagDialogState.AWAITING_CONFIRM, snap.state());
        assertEquals("c-1", snap.slots().get("confirmId"));
    }

    @Test
    void cancelFromAwaitingConfirmReturnsIdle() {
        MagDialogStateMachine fsm = machine();
        fsm.onUserTurn("run-c", "派发任务 7");
        org.mag.agentsvc.knowledge.MagAgentRequestContext.set(
            new org.mag.agentsvc.knowledge.MagAgentRequestContext.Ctx("run-c", null, null));
        try {
            fsm.onToolExecuted("prepareDispatch", Map.of("missionId", 7L, "result", Map.of("confirmId", "x")));
        } finally {
            org.mag.agentsvc.knowledge.MagAgentRequestContext.clear();
        }
        MagDialogSnapshot after = fsm.onUserTurn("run-c", "取消");
        assertEquals(MagDialogState.IDLE, after.state());
        assertFalse(after.slots().containsKey("confirmId"));
    }

    private static MagDialogStateMachine machine() {
        InMemoryStore store = new InMemoryStore();
        ObjectProvider<MagDialogStore> provider = new ObjectProvider<>() {
            @Override
            public MagDialogStore getObject() {
                return store;
            }

            @Override
            public MagDialogStore getObject(Object... args) {
                return store;
            }

            @Override
            public MagDialogStore getIfAvailable() {
                return store;
            }

            @Override
            public MagDialogStore getIfUnique() {
                return store;
            }
        };
        return new MagDialogStateMachine(provider);
    }

    static final class InMemoryStore implements MagDialogStore {
        private final Map<String, MagDialogSnapshot> map = new ConcurrentHashMap<>();

        @Override
        public MagDialogSnapshot load(String runId) {
            return map.getOrDefault(runId, MagDialogSnapshot.idle());
        }

        @Override
        public void save(String runId, MagDialogSnapshot snap) {
            map.put(runId, snap);
        }

        @Override
        public void delete(String runId) {
            map.remove(runId);
        }
    }
}
