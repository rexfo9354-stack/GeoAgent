package org.mag.agent.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.R;
import org.mag.common.core.exception.ServiceException;
import org.mag.security.MagOperatorContext;
import org.mag.security.utils.LoginHelper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识库 BFF：Sa-Token 鉴权 + 租户签发，转发 mag-knowledge-service。
 * 密钥仅存服务端；前端通过 /mag/knowledge/** 间接调用，不直连 :8089。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/mag/knowledge")
public class MagKnowledgeBffController {

    private final RestTemplate restTemplate = createRestTemplate();

    @Value("${mag.agent.knowledge.base-url:}")
    private String baseUrl;

    @Value("${mag.agent.knowledge.key:}")
    private String key;

    /** 文档入库：同步执行（分块→向量化→落库），任务留痕 */
    @PostMapping("/documents")
    public R<Map<String, Object>> ingest(@RequestBody IngestBody body) {
        IngestBody b = body == null ? new IngestBody() : body;
        Long tenantId = LoginHelper.getTenantId();
        String operator = MagOperatorContext.current();

        if (b.getTitle() == null || b.getTitle().isBlank()) {
            throw new ServiceException("title 不能为空");
        }
        if (b.getContent() == null || b.getContent().isBlank()) {
            throw new ServiceException("content 不能为空");
        }
        if (b.getContent().length() > 200000) {
            throw new ServiceException("content 超过 200000 字符上限");
        }

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("tenantId", tenantId);
        req.put("title", b.getTitle().trim());
        req.put("source", b.getSource() != null ? b.getSource() : "console");
        req.put("docType", b.getDocType() != null ? b.getDocType() : "text");
        req.put("content", b.getContent());
        req.put("createdBy", operator != null ? operator : String.valueOf(LoginHelper.getUserId()));
        if (b.getCollectionCode() != null && !b.getCollectionCode().isBlank()) {
            req.put("collectionCode", b.getCollectionCode().trim());
        }
        if (b.getChunkStrategy() != null && !b.getChunkStrategy().isBlank()) {
            req.put("chunkStrategy", b.getChunkStrategy().trim());
        }

        return R.ok((Map<String, Object>) forward("POST", "/knowledge/v1/documents", req));
    }

    /** 租户过滤检索 */
    @PostMapping("/search")
    public R<Map<String, Object>> search(@RequestBody SearchBody body) {
        SearchBody b = body == null ? new SearchBody() : body;
        if (b.getQuery() == null || b.getQuery().isBlank()) {
            throw new ServiceException("query 不能为空");
        }
        Long tenantId = LoginHelper.getTenantId();

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("tenantId", tenantId);
        req.put("query", b.getQuery().trim());
        req.put("topK", b.getTopK() != null ? b.getTopK() : 5);
        if (b.getMode() != null && !b.getMode().isBlank()) {
            req.put("mode", b.getMode());
        }
        if (b.getCollectionCodes() != null && !b.getCollectionCodes().isEmpty()) {
            req.put("collectionCodes", b.getCollectionCodes());
        }
        if (b.getRerank() != null) {
            req.put("rerank", b.getRerank());
        }

        return R.ok((Map<String, Object>) forward("POST", "/knowledge/v1/search", req));
    }

    @GetMapping("/collections")
    public R<Object> collections() {
        return R.ok(forward("GET", "/knowledge/v1/collections?tenantId=" + LoginHelper.getTenantId(), null));
    }

    @PostMapping("/collections")
    public R<Object> createCollection(@RequestBody Map<String, Object> body) {
        Map<String, Object> req = body == null ? new LinkedHashMap<>() : new LinkedHashMap<>(body);
        req.put("tenantId", LoginHelper.getTenantId());
        return R.ok(forward("POST", "/knowledge/v1/collections", req));
    }

    /** 检索调试台：稠密 / 稀疏 / RRF 融合三路对照 */
    @PostMapping("/search/debug")
    public R<Map<String, Object>> searchDebug(@RequestBody DebugBody body) {
        DebugBody b = body == null ? new DebugBody() : body;
        if (b.getQuery() == null || b.getQuery().isBlank()) {
            throw new ServiceException("query 不能为空");
        }
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("tenantId", LoginHelper.getTenantId());
        req.put("query", b.getQuery().trim());
        req.put("topK", b.getTopK() != null ? b.getTopK() : 5);
        if (b.getCandidateK() != null && b.getCandidateK() > 0) {
            req.put("candidateK", b.getCandidateK());
        }
        return R.ok((Map<String, Object>) forward("POST", "/knowledge/v1/search/debug", req));
    }

    /** 文件上传入库（PDF/DOCX/TXT/MD）：Tika 解析 → 异步入库，返回 taskId 供前端轮询 */
    @PostMapping("/documents/upload")
    public R<Map<String, Object>> upload(@RequestParam("file") MultipartFile file,
                                         @RequestParam(required = false) String title,
                                         @RequestParam(required = false) String source) {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("文件不能为空");
        }
        if (file.getSize() > 50L * 1024 * 1024) {
            throw new ServiceException("文件超过 50MB 上限");
        }
        Long tenantId = LoginHelper.getTenantId();
        String operator = MagOperatorContext.current();

        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        try {
            form.add("file", namedResource(file.getBytes(), file.getOriginalFilename()));
        } catch (Exception e) {
            throw new ServiceException("读取上传文件失败: " + e.getMessage());
        }
        form.add("tenantId", tenantId);
        if (title != null && !title.isBlank()) {
            form.add("title", title.trim());
        }
        form.add("source", source != null && !source.isBlank() ? source.trim() : "upload");
        form.add("createdBy", operator != null ? operator : String.valueOf(LoginHelper.getUserId()));

        return R.ok((Map<String, Object>) forwardMultipart("/knowledge/v1/documents/upload", form));
    }

    /** 重新向量化（不改分块，按当前 Embedding 模型重算） */
    @PostMapping("/documents/{id}/reembed")
    public R<Map<String, Object>> reembed(@PathVariable long id) {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok((Map<String, Object>) forward("POST",
            "/knowledge/v1/documents/" + id + "/reembed?tenantId=" + tenantId, null));
    }

    /** 当前租户文档列表 */
    @GetMapping("/documents")
    public R<List<Map<String, Object>>> list() {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok((List<Map<String, Object>>) forward("GET", "/knowledge/v1/documents?tenantId=" + tenantId, null));
    }

    /** 文档分块预览（仅当前租户） */
    @GetMapping("/documents/{id}/chunks")
    public R<Map<String, Object>> chunks(@PathVariable long id) {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok((Map<String, Object>) forward("GET",
            "/knowledge/v1/documents/" + id + "/chunks?tenantId=" + tenantId, null));
    }

    /** 删除文档（仅当前租户） */
    @DeleteMapping("/documents/{id}")
    public R<Map<String, Object>> delete(@PathVariable long id) {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok((Map<String, Object>) forward("DELETE", "/knowledge/v1/documents/" + id + "?tenantId=" + tenantId, null));
    }

    /** 入库任务状态（仅当前租户） */
    @GetMapping("/tasks/{id}")
    public R<Map<String, Object>> task(@PathVariable long id) {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok((Map<String, Object>) forward("GET", "/knowledge/v1/tasks/" + id + "?tenantId=" + tenantId, null));
    }

    // ---------- 检索评测（阶段4-F） ----------

    /** 评测用例列表 */
    @GetMapping("/eval/cases")
    public R<Object> evalCases() {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok(forward("GET", "/knowledge/v1/eval/cases?tenantId=" + tenantId, null));
    }

    /** 新增评测用例 */
    @PostMapping("/eval/cases")
    public R<Object> evalCaseCreate(@RequestBody Map<String, Object> body) {
        Map<String, Object> req = body != null ? new LinkedHashMap<>(body) : new LinkedHashMap<>();
        req.put("tenantId", LoginHelper.getTenantId());
        return R.ok(forward("POST", "/knowledge/v1/eval/cases", req));
    }

    /** 删除评测用例 */
    @DeleteMapping("/eval/cases/{id}")
    public R<Object> evalCaseDelete(@PathVariable long id) {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok(forward("DELETE", "/knowledge/v1/eval/cases/" + id + "?tenantId=" + tenantId, null));
    }

    /** 运行评测（单配置）：body 可带 mode/rerank/topK/ks/minScore，空则用服务默认 */
    @PostMapping("/eval/run")
    public R<Object> evalRun(@RequestBody(required = false) Map<String, Object> body) {
        Long tenantId = LoginHelper.getTenantId();
        Map<String, Object> req = body != null ? new LinkedHashMap<>(body) : new LinkedHashMap<>();
        req.put("tenantId", tenantId);
        return R.ok(forward("POST", "/knowledge/v1/eval/run", req));
    }

    /** 运行评测（配置矩阵）：modes × rerankOptions，一个批次号串起来便于横向对比 */
    @PostMapping("/eval/run/matrix")
    public R<Object> evalRunMatrix(@RequestBody(required = false) Map<String, Object> body) {
        Long tenantId = LoginHelper.getTenantId();
        Map<String, Object> req = body != null ? new LinkedHashMap<>(body) : new LinkedHashMap<>();
        req.put("tenantId", tenantId);
        return R.ok(forward("POST", "/knowledge/v1/eval/run/matrix", req));
    }

    /** 某批次的全部配置结果（对比表） */
    @GetMapping("/eval/runs/batch/{batchId}")
    public R<Object> evalBatch(@PathVariable String batchId) {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok(forward("GET", "/knowledge/v1/eval/runs/batch/" + batchId + "?tenantId=" + tenantId, null));
    }

    /** 评测历史 */
    @GetMapping("/eval/runs")
    public R<Object> evalRuns() {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok(forward("GET", "/knowledge/v1/eval/runs?tenantId=" + tenantId, null));
    }

    /** 评测详情 */
    @GetMapping("/eval/runs/{id}")
    public R<Object> evalRunDetail(@PathVariable long id) {
        Long tenantId = LoginHelper.getTenantId();
        return R.ok(forward("GET", "/knowledge/v1/eval/runs/" + id + "?tenantId=" + tenantId, null));
    }

    // ---------- 内部 ----------

    private Object forwardMultipart(String path, MultiValueMap<String, Object> form) {
        if (baseUrl == null || baseUrl.isBlank() || key == null || key.isBlank()) {
            throw new ServiceException("知识服务未配置（mag.agent.knowledge.base-url / key）");
        }
        String url = baseUrl.replaceAll("/$", "") + path;
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.MULTIPART_FORM_DATA);
        h.set("X-Mag-Knowledge-Key", key);
        HttpEntity<MultiValueMap<String, Object>> entity = new HttpEntity<>(form, h);
        try {
            ResponseEntity<Object> resp = restTemplate.exchange(url, HttpMethod.POST, entity, Object.class);
            return unwrap(resp.getBody());
        } catch (RestClientResponseException e) {
            log.warn("knowledge bff multipart fail {}: {} {}", url, e.getStatusCode(),
                trim(e.getResponseBodyAsString(), 300));
            throw new ServiceException("知识服务调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("knowledge bff multipart error {}: {}", url, e.getMessage());
            throw new ServiceException("知识服务调用失败: " + e.getMessage());
        }
    }

    /** 保留原始文件名，否则知识服务按 Tika 无法识别类型 */
    private static ByteArrayResource namedResource(byte[] bytes, String filename) {
        return new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename != null ? filename : "upload.bin";
            }
        };
    }

    private Object forward(String method, String path, Object body) {
        if (baseUrl == null || baseUrl.isBlank() || key == null || key.isBlank()) {
            throw new ServiceException("知识服务未配置（mag.agent.knowledge.base-url / key）");
        }
        String url = baseUrl.replaceAll("/$", "") + path;
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("X-Mag-Knowledge-Key", key);
        HttpEntity<Object> entity = new HttpEntity<>(body, h);

        try {
            ResponseEntity<Object> resp = restTemplate.exchange(
                url, HttpMethod.valueOf(method), entity, Object.class);
            return unwrap(resp.getBody());
        } catch (RestClientResponseException e) {
            log.warn("knowledge bff forward fail {} {}: {} {}", method, url, e.getStatusCode(),
                trim(e.getResponseBodyAsString(), 300));
            throw new ServiceException("知识服务调用失败: " + e.getStatusCode().value());
        } catch (ServiceException se) {
            throw se;
        } catch (Exception e) {
            log.warn("knowledge bff forward error {} {}: {}", method, url, e.getMessage());
            throw new ServiceException("知识服务调用失败: " + e.getMessage());
        }
    }

    /** 统一解析 R{code,msg,data}：非 200 转 ServiceException，成功返回 data */
    private static Object unwrap(Object respBody) {
        if (!(respBody instanceof Map<?, ?> map)) {
            throw new ServiceException("知识服务返回空响应");
        }
        Object code = map.get("code");
        Object data = map.get("data");
        Object msg = map.get("msg");
        if (code instanceof Number && ((Number) code).intValue() == 200) {
            return data;
        }
        throw new ServiceException(msg != null ? msg.toString() : "知识服务调用失败");
    }

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(3000);
        f.setReadTimeout(120000); // 入库可能涉及 embedding，放宽读超时
        return new RestTemplate(f);
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    @lombok.Data
    public static class IngestBody {
        private String title;
        private String source;
        private String docType;
        private String content;
        private String collectionCode;
        private String chunkStrategy;
    }

    @lombok.Data
    public static class SearchBody {
        private String query;
        private Integer topK;
        /** dense | sparse | bm25 | hybrid */
        private String mode;
        private java.util.List<String> collectionCodes;
        private Boolean rerank;
    }

    @lombok.Data
    public static class DebugBody {
        private String query;
        private Integer topK;
        private Integer candidateK;
        private java.util.List<String> collectionCodes;
    }
}
