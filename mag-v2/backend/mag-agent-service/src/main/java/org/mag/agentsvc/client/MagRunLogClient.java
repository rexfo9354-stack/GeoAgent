package org.mag.agentsvc.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 阶段7：LangChain4j 运行留痕回写 mag-server（落 mag_agent_run）。
 * agent-service 无数据库（设计红线），留痕走 HTTP 异步回写；失败仅记日志，不阻断主流程。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MagRunLogClient {

    private final RestTemplate agentRestTemplate;
    private final ObjectMapper objectMapper;

    @Value("${mag.agent.platform-base-url:http://127.0.0.1:8083}")
    private String platformBaseUrl;

    @Value("${mag.agent.tool-key:}")
    private String toolKey;

    private final ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mag-run-log");
        t.setDaemon(true);
        return t;
    });

    /**
     * 异步回写一条运行记录。question 截断至 1900（mag_agent_run.question varchar(2000)），
     * errorMsg 截断至 900；trace 序列化为 JSON 存 plan_json。
     */
    public void report(String runId, String question, String answer, String status,
                       String planner, Long durationMs, String errorMsg, Object trace) {
        pool.submit(() -> {
            try {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("runId", runId == null || runId.isBlank() ? "lc4j-" + System.currentTimeMillis() : runId);
                body.put("question", truncate(question, 1900));
                body.put("answer", answer);
                body.put("status", status == null ? "SUCCEEDED" : status);
                body.put("planner", planner == null ? "agentic" : planner);
                body.put("durationMs", durationMs);
                body.put("errorMsg", truncate(errorMsg, 900));
                body.put("traceJson", trace == null ? null : objectMapper.writeValueAsString(trace));
                HttpHeaders h = new HttpHeaders();
                h.setContentType(MediaType.APPLICATION_JSON);
                h.set("X-Mag-Agent-Key", toolKey);
                agentRestTemplate.postForEntity(platformBaseUrl + "/mag/agent/tools/run-log",
                        new HttpEntity<>(body, h), String.class);
            } catch (Exception e) {
                log.warn("run-log 回写失败: {}", e.getMessage());
            }
        });
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
