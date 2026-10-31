package org.mag.knsvc.web;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.mag.common.core.R;
import org.mag.knsvc.rag.MagVectorStore;
import org.mag.knsvc.service.MagFileParseService;
import org.mag.knsvc.service.MagHybridSearchService;
import org.mag.knsvc.service.MagKnowledgeAsyncService;
import org.mag.knsvc.service.MagKnowledgeService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/knowledge/v1")
public class MagKnowledgeController {

    private final MagKnowledgeService service;
    private final MagKnowledgeAsyncService asyncService;
    private final MagFileParseService fileParseService;
    private final MagHybridSearchService hybridSearchService;
    private final MagVectorStore store;

    @PostMapping("/documents")
    public R<Map<String, Object>> ingest(@RequestBody IngestBody body) {
        IngestBody b = body == null ? new IngestBody() : body;
        return R.ok(service.ingest(b.getTenantId(), b.getTitle(), b.getSource(),
            b.getDocType() == null ? "text" : b.getDocType(), b.getContent(), b.getCreatedBy(),
            b.getCollectionCode(), b.getChunkStrategy()));
    }

    @PostMapping("/documents/async")
    public R<Map<String, Object>> ingestAsync(@RequestBody IngestBody body) {
        IngestBody b = body == null ? new IngestBody() : body;
        return R.ok(asyncService.submitIngest(b.getTenantId(), b.getTitle(), b.getSource(),
            b.getDocType() == null ? "text" : b.getDocType(), b.getContent(), b.getCreatedBy(),
            b.getCollectionCode(), b.getChunkStrategy()));
    }

    @PostMapping("/documents/upload")
    public R<Map<String, Object>> upload(@RequestParam Long tenantId,
                                         @RequestParam(required = false) String title,
                                         @RequestParam(required = false) String source,
                                         @RequestParam(required = false) String createdBy,
                                         @RequestParam(required = false) String collectionCode,
                                         @RequestParam(required = false) String chunkStrategy,
                                         @RequestParam("file") MultipartFile file) {
        String filename = file.getOriginalFilename();
        String docType = fileParseService.detectDocType(filename);
        String content = fileParseService.extractText(file);
        String docTitle = (title != null && !title.isBlank()) ? title
            : (filename != null ? filename.replaceFirst("[.][^.]+$", "") : "未命名");
        return R.ok(asyncService.submitIngest(tenantId, docTitle, source, docType, content, createdBy,
            collectionCode, chunkStrategy));
    }

    @PostMapping("/search")
    public R<Map<String, Object>> search(@RequestBody SearchBody body) {
        SearchBody b = body == null ? new SearchBody() : body;
        String mode = hybridSearchService.effectiveMode(b.getMode());
        boolean rerank = Boolean.TRUE.equals(b.getRerank());
        return R.ok(hybridSearchService.search(b.getTenantId(), b.getQuery(), b.getTopK(), mode,
            b.getCollectionCodes(), rerank, b.getQueries(), b.getHydePassage(), b.getGraphExpand()));
    }

    @PostMapping("/search/debug")
    public R<Map<String, Object>> searchDebug(@RequestBody DebugBody body) {
        DebugBody b = body == null ? new DebugBody() : body;
        return R.ok(hybridSearchService.debug(b.getTenantId(), b.getQuery(), b.getTopK(), b.getCandidateK(),
            b.getCollectionCodes()));
    }

    @GetMapping("/collections")
    public R<List<Map<String, Object>>> collections(@RequestParam Long tenantId) {
        return R.ok(store.listCollections(tenantId));
    }

    @PostMapping("/collections")
    public R<Map<String, Object>> createCollection(@RequestBody CollectionBody body) {
        CollectionBody b = body == null ? new CollectionBody() : body;
        if (b.getTenantId() == null || b.getCode() == null || b.getCode().isBlank()) {
            throw new org.mag.common.core.exception.ServiceException("tenantId/code 不能为空");
        }
        long id = store.insertCollection(b.getTenantId(), b.getCode().trim(),
            b.getName() == null || b.getName().isBlank() ? b.getCode().trim() : b.getName().trim(),
            b.getDescription(), b.getChunkStrategy());
        return R.ok(Map.of("id", id, "code", b.getCode().trim()));
    }

    @GetMapping("/documents")
    public R<List<Map<String, Object>>> list(@RequestParam Long tenantId) {
        return R.ok(service.listDocuments(tenantId));
    }

    @GetMapping("/documents/{id}/chunks")
    public R<Map<String, Object>> chunks(@PathVariable long id, @RequestParam Long tenantId) {
        return R.ok(service.chunks(tenantId, id));
    }

    @PostMapping("/documents/{id}/reembed")
    public R<Map<String, Object>> reembed(@PathVariable long id, @RequestParam Long tenantId) {
        return R.ok(service.reembed(tenantId, id));
    }

    @DeleteMapping("/documents/{id}")
    public R<Map<String, Object>> delete(@PathVariable long id, @RequestParam Long tenantId) {
        return R.ok(service.deleteDocument(tenantId, id));
    }

    @GetMapping("/tasks/{id}")
    public R<Map<String, Object>> task(@PathVariable long id, @RequestParam Long tenantId) {
        return R.ok(service.getTask(tenantId, id));
    }

    @Data
    public static class IngestBody {
        private Long tenantId;
        private String title;
        private String source;
        private String docType;
        private String content;
        private String createdBy;
        private String collectionCode;
        private String chunkStrategy;
    }

    @Data
    public static class SearchBody {
        private Long tenantId;
        private String query;
        private Integer topK;
        /** dense | sparse | bm25 | hybrid */
        private String mode;
        private List<String> collectionCodes;
        private Boolean rerank;
        /** 多查询扩展（不含主 query；服务端会与 query 合并去重） */
        private List<String> queries;
        /** HyDE：假想答案段落，用于 dense 补召回 */
        private String hydePassage;
        /** 图扩展：同文档邻接 + 同 parent 兄弟；null=跟配置 */
        private Boolean graphExpand;
    }

    @Data
    public static class DebugBody {
        private Long tenantId;
        private String query;
        private Integer topK;
        private Integer candidateK;
        private List<String> collectionCodes;
    }

    @Data
    public static class CollectionBody {
        private Long tenantId;
        private String code;
        private String name;
        private String description;
        private String chunkStrategy;
    }
}
