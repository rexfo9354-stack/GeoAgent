package org.mag.agent.mcp;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 启动后把 mag_mcp_server 表内的登记下发到 mag-agent-service。
 *
 * <p>docker compose 同时拉起时 agent-service 可能尚未就绪，做有限重试（不阻塞启动线程）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagMcpServerBootstrap {

    private static final int MAX_ATTEMPTS = 5;
    private static final long RETRY_INTERVAL_MS = 5000L;

    private final MagMcpServerService service;

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        Thread t = new Thread(this::syncWithRetry, "mag-mcp-sync");
        t.setDaemon(true);
        t.start();
    }

    private void syncWithRetry() {
        for (int i = 1; i <= MAX_ATTEMPTS; i++) {
            try {
                var servers = service.syncAll();
                log.info("mcp server 同步完成: count={}", servers.size());
                return;
            } catch (Exception e) {
                log.warn("mcp server 同步失败（第 {}/{} 次）: {}", i, MAX_ATTEMPTS, e.getMessage());
            }
            try {
                Thread.sleep(RETRY_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
