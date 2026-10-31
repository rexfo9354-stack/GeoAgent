package org.mag.agent.workflow;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 运行取消登记表：run/stream 长任务可在任意时刻被取消，引擎在轮次/节点/重试前检查。
 * 仅保留在本次进程内（重启后残留的 RUNNING 视为已中断，由其状态展示，不做自动重放）。
 */
@Component
public class WorkflowRunRegistry {

    private final Map<String, AtomicBoolean> cancelFlags = new ConcurrentHashMap<>();

    public void begin(String runId) {
        cancelFlags.put(runId, new AtomicBoolean(false));
    }

    public void cancel(String runId) {
        AtomicBoolean flag = cancelFlags.get(runId);
        if (flag != null) {
            flag.set(true);
        }
    }

    /**
     * 是否已取消。子运行 id 形如 {@code {rootRunId}:{nodeId}#{index}}，
     * 取消根运行后，所有子运行在下一次检查点按前缀自然命中。
     */
    public boolean isCancelled(String runId) {
        String cur = runId;
        while (cur != null && !cur.isEmpty()) {
            AtomicBoolean flag = cancelFlags.get(cur);
            if (flag != null && flag.get()) {
                return true;
            }
            int idx = cur.lastIndexOf(':');
            if (idx < 0) {
                return false;
            }
            cur = cur.substring(0, idx);
        }
        return false;
    }

    public void end(String runId) {
        cancelFlags.remove(runId);
    }
}
