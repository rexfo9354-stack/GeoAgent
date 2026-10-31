package org.mag.agent.workflow;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 迭代专用线程池。
 *
 * <p>必须与引擎的 {@code nodePool} 隔离：容器节点占用一个 nodePool 线程等待子图结果，
 * 若「迭代并发 N × 每子图 M 节点」把 nodePool 占满，而子图调度又在等 nodePool，就会死锁。</p>
 */
@Slf4j
@Component
public class WorkflowIterationPool {

    private final ExecutorService pool;

    public WorkflowIterationPool(@Value("${mag.workflow.max-iteration-concurrency:8}") int concurrency) {
        int threads = Math.max(1, Math.min(32, concurrency));
        this.pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "mag-wf-iter");
            t.setDaemon(true);
            return t;
        });
        log.info("workflow iteration pool ready: threads={}", threads);
    }

    public ExecutorService get() {
        return pool;
    }
}
