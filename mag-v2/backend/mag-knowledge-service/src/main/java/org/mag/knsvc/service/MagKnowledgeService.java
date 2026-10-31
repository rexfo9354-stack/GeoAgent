package org.mag.knsvc.service;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.mag.knsvc.config.MagKnowledgeProps;
import org.mag.knsvc.rag.MagChunkPiece;
import org.mag.knsvc.rag.MagChunker;
import org.mag.knsvc.rag.MagVectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识入库 / 检索核心。
 * 阶段2：入库为同步执行 + kb_ingest_task 留痕；文本类（text/md）先行，Tika 文件解析随管理端阶段。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagKnowledgeService {

    private final MagKnowledgeProps props;
    private final MagChunker chunker;
    private final MagVectorStore store;
    private final EmbeddingModel embeddingModel;

    // ---------- 入库 ----------

    public Map<String, Object> ingest(Long tenantId, String title, String source, String docType,
                                      String content, String createdBy) {
        return ingest(tenantId, title, source, docType, content, createdBy, null, null, null);
    }

    public Map<String, Object> ingest(Long tenantId, String title, String source, String docType,
                                      String content, String createdBy, String collectionCode, String chunkStrategy) {
        return ingest(tenantId, title, source, docType, content, createdBy, collectionCode, chunkStrategy, null);
    }

    /**
     * @param existingTaskId 异步提交时由外层先 insertTask 再传入；null 则本方法自行建任务（同步入库）。
     */
    public Map<String, Object> ingest(Long tenantId, String title, String source, String docType,
                                      String content, String createdBy, String collectionCode, String chunkStrategy,
                                      Long existingTaskId) {
        validateIngest(tenantId, title, content);
        String t = title.trim();
        String model = props.getEmbedding().getModel();
        int dim = props.getEmbedding().getDim();
        String strategy = chunkStrategy == null || chunkStrategy.isBlank()
            ? props.getChunk().getStrategy() : chunkStrategy;
        Long collectionId = store.resolveCollectionId(tenantId,
            collectionCode == null || collectionCode.isBlank() ? "default" : collectionCode);
        if (collectionId == null) {
            throw new ServiceException("知识集合不存在: " + collectionCode);
        }

        long taskId = existingTaskId != null ? existingTaskId : store.insertTask(tenantId);
        if (existingTaskId != null) {
            store.updateTaskStatus(taskId, "RUNNING");
        }
        long t0 = System.currentTimeMillis();
        Long docId = null;
        try {
            List<MagChunkPiece> pieces = chunker.chunkPieces(content, strategy);
            if (pieces.isEmpty()) {
                throw new ServiceException("分块结果为空（内容全为空白）");
            }
            // 仅 leaf 向量化；parent 只存正文供展开
            List<Integer> leafIndexes = new ArrayList<>();
            List<TextSegment> segments = new ArrayList<>();
            for (int i = 0; i < pieces.size(); i++) {
                MagChunkPiece p = pieces.get(i);
                if ("leaf".equals(p.level())) {
                    leafIndexes.add(i);
                    segments.add(TextSegment.from(p.content(), new Metadata().put("seq", i)));
                }
            }
            if (segments.isEmpty()) {
                throw new ServiceException("无 leaf 分块可向量化");
            }
            List<Embedding> embeddings = embeddingModel.embedAll(segments).content();
            if (embeddings.size() != segments.size()) {
                throw new ServiceException("embedding 数量与分块不一致: " + embeddings.size() + "/" + segments.size());
            }
            int actualDim = embeddings.get(0).vector().length;
            if (actualDim != dim) {
                throw new ServiceException("Embedding 维度不一致：模型输出 " + actualDim + "，配置/表结构 " + dim
                    + "。换模型必须同步新迁移重建 kb_chunk.embedding");
            }

            docId = store.insertDocument(tenantId, collectionId, t, source, docType, model, dim, strategy, createdBy);
            Map<Integer, Long> parentSeqToId = new HashMap<>();
            Map<Integer, Long> pieceIndexToId = new HashMap<>();
            int embPtr = 0;
            for (int i = 0; i < pieces.size(); i++) {
                MagChunkPiece p = pieces.get(i);
                float[] vec = null;
                String embModel = null;
                if ("leaf".equals(p.level())) {
                    vec = embeddings.get(embPtr++).vector();
                    embModel = model;
                }
                Long parentDbId = null;
                if (p.parentSeq() != null) {
                    parentDbId = parentSeqToId.get(p.parentSeq());
                }
                long chunkId = store.insertChunkFull(docId, tenantId, collectionId, i, p.content(), null,
                    vec, embModel, p.level(), p.kind(), parentDbId);
                pieceIndexToId.put(i, chunkId);
                if ("parent".equals(p.level())) {
                    // parentSeq 在 MagChunker 中用父块出现顺序 0..n-1
                    parentSeqToId.put(parentSeqToId.size(), chunkId);
                }
            }
            store.updateDocumentStatus(docId, "READY", pieces.size());

            int duration = (int) (System.currentTimeMillis() - t0);
            store.finishTask(taskId, "SUCCEEDED", pieces.size(), null, duration, docId);
            log.info("ingest ok tenant={} doc={} pieces={} leaf={} strategy={} {}ms",
                tenantId, docId, pieces.size(), leafIndexes.size(), strategy, duration);

            Map<String, Object> vo = new LinkedHashMap<>();
            vo.put("taskId", taskId);
            vo.put("documentId", docId);
            vo.put("chunkCount", pieces.size());
            vo.put("leafCount", leafIndexes.size());
            vo.put("collectionId", collectionId);
            vo.put("chunkStrategy", strategy);
            vo.put("embeddingModel", model);
            vo.put("durationMs", duration);
            return vo;
        } catch (Exception e) {
            int duration = (int) (System.currentTimeMillis() - t0);
            if (docId != null) {
                store.updateDocumentStatus(docId, "FAILED", null);
            }
            store.finishTask(taskId, "FAILED", 0, trim(e.getMessage(), 900), duration, docId);
            log.warn("ingest failed tenant={} title={}: {}", tenantId, t, e.getMessage());
            if (e instanceof ServiceException se) {
                throw se;
            }
            throw new ServiceException("知识入库失败: " + e.getMessage());
        }
    }

    // ---------- 检索 ----------

    public Map<String, Object> search(Long tenantId, String query, Integer topK) {
        if (tenantId == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        if (query == null || query.isBlank()) {
            throw new ServiceException("query 不能为空");
        }
        int k = topK == null || topK <= 0 ? props.getSearch().getDefaultTopK()
            : Math.min(topK, props.getSearch().getMaxTopK());

        long t0 = System.currentTimeMillis();
        String model = props.getEmbedding().getModel();
        float[] qvec = embeddingModel.embed(query.trim()).content().vector();
        List<Map<String, Object>> rows = store.search(tenantId, qvec, k);

        List<Map<String, Object>> hits = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> h = new LinkedHashMap<>();
            h.put("documentId", r.get("document_id"));
            h.put("title", r.get("title"));
            h.put("source", r.get("source"));
            h.put("page", r.get("page"));
            h.put("seqNo", r.get("seq_no"));
            h.put("content", r.get("content"));
            h.put("score", r.get("score"));
            hits.add(h);
        }
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("status", "OK");
        vo.put("query", query.trim());
        vo.put("tenantId", tenantId);
        vo.put("embeddingModel", model);
        vo.put("tookMs", System.currentTimeMillis() - t0);
        vo.put("hits", hits);
        return vo;
    }

    // ---------- 查询 / 删除 ----------

    public List<Map<String, Object>> listDocuments(Long tenantId) {
        if (tenantId == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        return store.listDocuments(tenantId);
    }

    public Map<String, Object> deleteDocument(Long tenantId, long documentId) {
        if (tenantId == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        Map<String, Object> doc = store.getDocument(tenantId, documentId);
        if (doc == null) {
            throw new ServiceException("文档不存在或无权访问");
        }
        store.updateDocumentStatus(documentId, "DELETED", null);
        // ON DELETE CASCADE：分块随文档删除
        store.deleteDocumentRow(tenantId, documentId);
        return doc;
    }

    public Map<String, Object> getTask(Long tenantId, long taskId) {
        Map<String, Object> task = tenantId == null ? null : store.getTask(tenantId, taskId);
        if (task == null) {
            throw new ServiceException("任务不存在或无权访问");
        }
        return task;
    }

    /**
     * 重新向量化：不改分块、只按当前 Embedding 模型重算向量。
     * 用途：换模型或历史向量损坏时重建；维度不一致直接失败（禁止静默换维）。
     */
    public Map<String, Object> reembed(Long tenantId, long documentId) {
        if (tenantId == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        Map<String, Object> doc = store.getDocument(tenantId, documentId);
        if (doc == null) {
            throw new ServiceException("文档不存在或无权访问");
        }
        List<Map<String, Object>> rows = store.listChunksForEmbed(tenantId, documentId);
        if (rows.isEmpty()) {
            throw new ServiceException("文档无可重建的分块");
        }

        String model = props.getEmbedding().getModel();
        int dim = props.getEmbedding().getDim();
        long t0 = System.currentTimeMillis();

        List<TextSegment> segments = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            segments.add(TextSegment.from(String.valueOf(r.get("content"))));
        }
        List<Embedding> embeddings = embeddingModel.embedAll(segments).content();
        if (embeddings.size() != rows.size()) {
            throw new ServiceException("embedding 数量与分块不一致: " + embeddings.size() + "/" + rows.size());
        }
        int actualDim = embeddings.get(0).vector().length;
        if (actualDim != dim) {
            throw new ServiceException("Embedding 维度不一致：模型输出 " + actualDim + "，表结构 " + dim);
        }

        for (int i = 0; i < rows.size(); i++) {
            Object seq = rows.get(i).get("seq_no");
            store.updateChunkEmbedding(tenantId, documentId, ((Number) seq).intValue(),
                embeddings.get(i).vector(), model);
        }
        store.updateDocumentEmbeddingModel(tenantId, documentId, model);

        int duration = (int) (System.currentTimeMillis() - t0);
        log.info("reembed ok tenant={} doc={} chunks={} {}ms", tenantId, documentId, rows.size(), duration);

        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("documentId", documentId);
        vo.put("chunkCount", rows.size());
        vo.put("embeddingModel", model);
        vo.put("durationMs", duration);
        return vo;
    }

    /** 分块预览：用于核对切分质量（P0 调试台配套） */
    public Map<String, Object> chunks(Long tenantId, long documentId) {
        if (tenantId == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        Map<String, Object> doc = store.getDocument(tenantId, documentId);
        if (doc == null) {
            throw new ServiceException("文档不存在或无权访问");
        }
        List<Map<String, Object>> list = store.listChunks(tenantId, documentId);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("document", doc);
        vo.put("chunkCount", list.size());
        vo.put("chunks", list);
        return vo;
    }

    // ---------- 内部 ----------

    private void validateIngest(Long tenantId, String title, String content) {
        if (tenantId == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        if (title == null || title.isBlank()) {
            throw new ServiceException("title 不能为空");
        }
        if (content == null || content.isBlank()) {
            throw new ServiceException("content 不能为空");
        }
        if (content.length() > props.getSearch().getMaxContentLength()) {
            throw new ServiceException("content 超过上限 " + props.getSearch().getMaxContentLength() + " 字符");
        }
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
