package org.mag.agent.service;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.agent.entity.MagAgentRun;
import org.mag.agent.mapper.MagAgentRunMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 阶段7：LangChain4j 运行留痕落库。
 * mag-agent-service 无数据库（设计红线），其运行（agentic 值班简报 / 流式对话 / HITL 派发）
 * 经 HTTP 回写本服务，统一落 mag_agent_run，与旧链路运行记录同表可查。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagAgentRunLogService {

    private final MagAgentRunMapper runMapper;

    public Map<String, Object> log(MagAgentRunLogBody b) {
        if (b == null || b.getRunId() == null || b.getRunId().isBlank()) {
            throw new org.mag.common.core.exception.ServiceException("runId 不能为空");
        }
        MagAgentRun run = new MagAgentRun();
        run.setRunId(b.getRunId());
        run.setTenantId(1L);
        run.setOperator("lc4j-agent-service");
        run.setQuestion(truncate(b.getQuestion(), 2000));
        run.setPlanJson(b.getTraceJson());
        run.setAnswer(b.getAnswer());
        run.setStatus(b.getStatus() == null || b.getStatus().isBlank() ? "SUCCEEDED" : b.getStatus());
        run.setPlanner(b.getPlanner() == null || b.getPlanner().isBlank() ? "agentic" : b.getPlanner());
        run.setDifyStatus("SKIPPED");
        run.setErrorMsg(truncate(b.getErrorMsg(), 1000));
        run.setDurationMs(b.getDurationMs());
        run.setFinishedAt(LocalDateTime.now());
        try {
            runMapper.insert(run);
        } catch (Exception e) {
            // 同 runId 重复回写（重试）时唯一键冲突：视为已留痕
            log.warn("run-log insert skipped: {}", e.getMessage());
            return Map.of("runId", b.getRunId(), "logged", false, "reason", "duplicate-or-error");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("runId", b.getRunId());
        out.put("id", run.getId());
        out.put("logged", true);
        return out;
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** 回写请求体（agent-service → mag-server） */
    @Data
    public static class MagAgentRunLogBody {
        private String runId;
        private String question;
        private String answer;
        private String status;
        private String planner;
        private Integer durationMs;
        private String errorMsg;
        private String traceJson;
    }
}
