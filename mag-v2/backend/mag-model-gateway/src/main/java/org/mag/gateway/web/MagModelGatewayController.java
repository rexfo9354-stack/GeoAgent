package org.mag.gateway.web;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import org.mag.common.core.R;
import org.mag.gateway.service.MagModelGatewayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Model Gateway API（/model/v1/**，经 MagModelKeyFilter 鉴权）。
 * 调用方：mag-agent-service（chat）、mag-knowledge-service（embedding）。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/model/v1")
public class MagModelGatewayController {

    private final MagModelGatewayService service;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 对话补全 */
    @PostMapping("/chat")
    public R<Map<String, Object>> chat(@RequestBody ChatBody body,
                                       @RequestHeader(value = "X-Mag-Caller", defaultValue = "unknown") String caller) {
        ChatBody b = body == null ? new ChatBody() : body;
        return R.ok(service.chat(b.getProvider(), b.getModel(), b.getMessages(),
            b.getTemperature(), b.getMaxTokens(), b.getTools(), caller));
    }

    /**
     * 对话补全（流式 SSE 透传）：上游 OpenAI 兼容 delta 原样下发，不包 R 信封。
     * 调用方直接读 text/event-stream；错误以 event: error 下发。
     */
    @PostMapping(value = "/chat/stream")
    public void chatStream(@RequestBody ChatBody body,
                           @RequestHeader(value = "X-Mag-Caller", defaultValue = "unknown") String caller,
                           HttpServletResponse response) throws IOException {
        ChatBody b = body == null ? new ChatBody() : body;
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("text/event-stream;charset=UTF-8");
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        ServletOutputStream out = response.getOutputStream();
        try {
            service.chatStream(b.getProvider(), b.getModel(), b.getMessages(), b.getTemperature(),
                b.getMaxTokens(), b.getTools(), caller, out);
        } catch (Exception e) {
            log.warn("chat stream fail: {}", e.getMessage());
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            out.write(("event: error\ndata: " + objectMapper.writeValueAsString(Map.of("message", msg)) + "\n\n")
                .getBytes(StandardCharsets.UTF_8));
        }
        out.flush();
    }

    /** 文本向量化 */
    @PostMapping("/embed")
    public R<Map<String, Object>> embed(@RequestBody EmbedBody body,
                                        @RequestHeader(value = "X-Mag-Caller", defaultValue = "unknown") String caller) {
        EmbedBody b = body == null ? new EmbedBody() : body;
        return R.ok(service.embed(b.getProvider(), b.getModel(), b.getTexts(), caller));
    }

    /** 用量查询 */
    @GetMapping("/usage")
    public R<Map<String, Object>> usage() {
        return R.ok(service.usage());
    }

    /** Provider 熔断状态（运维诊断） */
    @GetMapping("/circuit")
    public R<Map<String, Object>> circuit() {
        return R.ok(service.circuitSnapshot());
    }

    /** 用量趋势（bucket=hour|day，hours=回看小时数） */
    @GetMapping("/usage/timeseries")
    public R<Map<String, Object>> usageTimeseries(@RequestParam(defaultValue = "hour") String bucket,
                                                  @RequestParam(defaultValue = "24") int hours) {
        return R.ok(service.usageTimeseries(bucket, hours));
    }

    /** 用量分布（dim=model|caller|provider） */
    @GetMapping("/usage/breakdown")
    public R<Map<String, Object>> usageBreakdown(@RequestParam(defaultValue = "model") String dim,
                                                 @RequestParam(defaultValue = "168") int hours) {
        return R.ok(service.usageBreakdown(dim, hours));
    }

    @Data
    public static class ChatBody {
        private String provider;
        private String model;
        /** OpenAI 消息数组；含 tool_calls 回合时值为嵌套结构，故用 Object 值 */
        private List<Map<String, Object>> messages;
        private Double temperature;
        private Integer maxTokens;
        /** OpenAI 兼容 tools 数组（agent-service 工具调用透传） */
        private List<Map<String, Object>> tools;
    }

    @Data
    public static class EmbedBody {
        private String provider;
        private String model;
        private List<String> texts;
    }
}
