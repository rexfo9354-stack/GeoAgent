package org.mag.agent.dify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Dify Chat App API。密钥仅服务端；user = mag:{tenant}:{user}:{run}。
 */
@Slf4j
@Component
public class MagDifyKnowledgeClient {

    private static final Pattern THINK_BLOCK = Pattern.compile("(?is)<think>.*?</think>");

    private final ObjectMapper objectMapper;
    private final RestTemplate difyRestTemplate;

    @Value("${mag.agent.dify.enabled:false}")
    private boolean enabled;

    @Value("${mag.agent.dify.base-url:}")
    private String baseUrl;

    @Value("${mag.agent.dify.api-key:}")
    private String apiKey;

    /** 工作台浮层应用 Key；空则回退 mag.agent.dify.api-key */
    @Value("${mag.agent.dify.dashboard-api-key:}")
    private String dashboardApiKey;

    @Value("${mag.agent.dify.user-prefix:mag}")
    private String userPrefix;

    public MagDifyKnowledgeClient(
        ObjectMapper objectMapper,
        @Value("${mag.agent.dify.connect-timeout-ms:5000}") int connectTimeoutMs,
        @Value("${mag.agent.dify.read-timeout-ms:120000}") int readTimeoutMs
    ) {
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(connectTimeoutMs);
        f.setReadTimeout(readTimeoutMs);
        this.difyRestTemplate = new RestTemplate(f);
    }

    public Result retrieve(String question, String runId) {
        return retrieve(question, runId, null, null);
    }

    public Result retrieve(String question, String runId, Long tenantId, Long userId) {
        Result r = new Result();
        if (!enabled) {
            r.setStatus("SKIPPED");
            r.setNote("Dify 未启用（mag.agent.dify.enabled=false）");
            return r;
        }
        if (baseUrl == null || baseUrl.isBlank() || apiKey == null || apiKey.isBlank()
            || apiKey.startsWith("CHANGE_ME")) {
            r.setStatus("SKIPPED");
            r.setNote("Dify enabled 但 base-url/api-key 未配置");
            return r;
        }
        ChatTurn turn = postChat(apiKey, question, null, userTag(tenantId, userId, runId), 4000);
        r.setStatus(turn.getStatus());
        r.setNote(turn.getNote());
        r.setSnippet(turn.getAnswer());
        return r;
    }

    /**
     * 工作台多轮对话。conversationId 为空则新开会话；密钥优先 dashboard-api-key。
     */
    public ChatTurn dashboardChat(String question, String conversationId, Long tenantId, Long userId) {
        String key = (dashboardApiKey != null && !dashboardApiKey.isBlank()
            && !dashboardApiKey.startsWith("CHANGE_ME"))
            ? dashboardApiKey
            : apiKey;
        return postChat(key, question, conversationId, userTag(tenantId, userId, "dash"), 8000);
    }

    private String userTag(Long tenantId, Long userId, String suffix) {
        return userPrefix + ":"
            + (tenantId == null ? "0" : tenantId) + ":"
            + (userId == null ? "0" : userId) + ":"
            + (suffix == null || suffix.isBlank() ? "anon" : suffix);
    }

    private ChatTurn postChat(String key, String question, String conversationId, String user, int maxAnswer) {
        ChatTurn r = new ChatTurn();
        if (!enabled) {
            r.setStatus("SKIPPED");
            r.setNote("Dify 未启用（mag.agent.dify.enabled=false）");
            return r;
        }
        if (baseUrl == null || baseUrl.isBlank() || key == null || key.isBlank() || key.startsWith("CHANGE_ME")) {
            r.setStatus("SKIPPED");
            r.setNote("Dify enabled 但 base-url/api-key 未配置");
            return r;
        }
        String url = baseUrl.replaceAll("/$", "") + "/chat-messages";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("inputs", Map.of());
        body.put("query", question == null ? "" : question);
        body.put("response_mode", "blocking");
        body.put("user", user);
        if (conversationId != null && !conversationId.isBlank()) {
            body.put("conversation_id", conversationId.trim());
        }

        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(key.trim());

        try {
            ResponseEntity<String> resp = difyRestTemplate.postForEntity(
                url, new HttpEntity<>(body, h), String.class);
            JsonNode root = objectMapper.readTree(resp.getBody());
            String answer = firstText(root, "answer", "text", "output");
            if (answer == null || answer.isBlank()) {
                answer = root.toString();
            }
            answer = THINK_BLOCK.matcher(answer).replaceAll("").trim();
            if (answer.length() > maxAnswer) {
                answer = answer.substring(0, maxAnswer) + "...";
            }
            r.setStatus("OK");
            r.setAnswer(answer);
            r.setNote("dify chat-messages ok");
            String conv = firstText(root, "conversation_id");
            r.setConversationId(conv != null && !conv.isBlank() ? conv : conversationId);
            log.info("dify chat ok user={} chars={}", user, answer.length());
            return r;
        } catch (RestClientResponseException e) {
            String msg = e.getStatusCode().value() + " " + trim(e.getResponseBodyAsString(), 400);
            log.warn("dify chat http fail user={}: {}", user, msg);
            r.setStatus("FAILED");
            r.setNote(msg);
            r.setConversationId(conversationId);
            return r;
        } catch (Exception e) {
            log.warn("dify chat error user={}: {}", user, e.getMessage());
            r.setStatus("FAILED");
            r.setNote(trim(e.getMessage(), 400));
            r.setConversationId(conversationId);
            return r;
        }
    }

    private static String firstText(JsonNode root, String... fields) {
        for (String f : fields) {
            JsonNode n = root.path(f);
            if (n.isTextual() && !n.asText().isBlank()) {
                return n.asText();
            }
        }
        return null;
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    @Data
    public static class Result {
        private String status;
        private String note;
        private String snippet;
    }

    @Data
    public static class ChatTurn {
        private String status;
        private String note;
        private String answer;
        private String conversationId;
    }
}
