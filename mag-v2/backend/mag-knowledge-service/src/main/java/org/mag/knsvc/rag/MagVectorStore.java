package org.mag.knsvc.rag;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * pgvector + 全文（tsvector）访问。
 * 红线：所有查询必须在 WHERE 层强制 tenant_id 过滤。
 */
@Repository
@RequiredArgsConstructor
public class MagVectorStore {

    private final JdbcTemplate jdbc;

    // ---------- 集合 ----------

    public long insertCollection(long tenantId, String code, String name, String description, String chunkStrategy) {
        Long id = jdbc.queryForObject("""
            INSERT INTO kb_collection (tenant_id, code, name, description, chunk_strategy)
            VALUES (?, ?, ?, ?, ?) RETURNING id
            """, Long.class, tenantId, code, name, description,
            chunkStrategy == null || chunkStrategy.isBlank() ? "parent_child" : chunkStrategy);
        return id == null ? -1 : id;
    }

    public List<Map<String, Object>> listCollections(long tenantId) {
        return jdbc.queryForList("""
            SELECT id, code, name, description, embedding_model, embedding_dim, chunk_strategy, status, created_at
            FROM kb_collection WHERE tenant_id IN (0, ?) AND status = 'ACTIVE' ORDER BY id
            """, tenantId);
    }

    public Map<String, Object> findCollection(long tenantId, String code) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT id, code, name, description, chunk_strategy, status
            FROM kb_collection WHERE tenant_id IN (0, ?) AND code = ? AND status = 'ACTIVE'
            ORDER BY CASE WHEN tenant_id = ? THEN 0 ELSE 1 END LIMIT 1
            """, tenantId, code, tenantId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int countReadyDocuments(long tenantId, String collectionCode) {
        Integer n = jdbc.queryForObject("""
            SELECT COUNT(*) FROM kb_document d
            JOIN kb_collection c ON c.id = d.collection_id
            WHERE d.tenant_id = ? AND c.code = ? AND d.status = 'READY'
            """, Integer.class, tenantId, collectionCode);
        return n == null ? 0 : n;
    }

    public Long resolveCollectionId(long tenantId, String code) {
        String c = code == null || code.isBlank() ? "default" : code.trim();
        Map<String, Object> col = findCollection(tenantId, c);
        if (col != null) {
            return ((Number) col.get("id")).longValue();
        }
        // 自动创建租户 default
        if ("default".equals(c)) {
            return insertCollection(tenantId, "default", "默认知识库", "系统默认集合", "parent_child");
        }
        return null;
    }

    public List<Long> resolveCollectionIds(long tenantId, List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            Long id = resolveCollectionId(tenantId, "default");
            return id == null ? List.of() : List.of(id);
        }
        List<Long> ids = new ArrayList<>();
        for (String code : codes) {
            Long id = resolveCollectionId(tenantId, code);
            if (id != null) ids.add(id);
        }
        return ids;
    }

    // ---------- 文档 ----------

    public long insertDocument(long tenantId, Long collectionId, String title, String source, String docType,
                               String embeddingModel, int embeddingDim, String chunkStrategy, String createdBy) {
        Long id = jdbc.queryForObject("""
            INSERT INTO kb_document (tenant_id, collection_id, title, source, doc_type, embedding_model, embedding_dim,
                                     chunk_strategy, status, created_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PROCESSING', ?) RETURNING id
            """, Long.class, tenantId, collectionId, title, source, docType, embeddingModel, embeddingDim,
            chunkStrategy, createdBy);
        return id == null ? -1 : id;
    }

    public void updateDocumentStatus(long documentId, String status, Integer chunkCount) {
        jdbc.update("UPDATE kb_document SET status = ?, chunk_count = COALESCE(?, chunk_count), updated_at = NOW() WHERE id = ?",
            status, chunkCount, documentId);
    }

    public List<Map<String, Object>> listDocuments(long tenantId) {
        return jdbc.queryForList("""
            SELECT d.id, d.title, d.source, d.doc_type, d.embedding_model, d.embedding_dim, d.chunk_count, d.status,
                   d.created_by, d.created_at, d.collection_id, c.code AS collection_code, d.chunk_strategy
            FROM kb_document d
            LEFT JOIN kb_collection c ON c.id = d.collection_id
            WHERE d.tenant_id = ? ORDER BY d.id DESC
            """, tenantId);
    }

    public Map<String, Object> getDocument(long tenantId, long documentId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT d.id, d.title, d.source, d.doc_type, d.embedding_model, d.chunk_count, d.status, d.created_at,
                   d.collection_id, c.code AS collection_code, d.chunk_strategy
            FROM kb_document d
            LEFT JOIN kb_collection c ON c.id = d.collection_id
            WHERE d.tenant_id = ? AND d.id = ?
            """, tenantId, documentId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public void deleteDocumentRow(long tenantId, long documentId) {
        jdbc.update("DELETE FROM kb_document WHERE tenant_id = ? AND id = ?", tenantId, documentId);
    }

    // ---------- 分块 / 向量 ----------

    public long insertChunkFull(long documentId, long tenantId, Long collectionId, int seqNo, String content,
                                Integer page, float[] embedding, String embeddingModel,
                                String level, String kind, Long parentId) {
        Long id = jdbc.queryForObject("""
            INSERT INTO kb_chunk (document_id, tenant_id, collection_id, seq_no, content, page,
                                  embedding, embedding_model, chunk_level, chunk_kind, parent_id)
            VALUES (?, ?, ?, ?, ?, ?, CAST(? AS vector), ?, ?, ?, ?) RETURNING id
            """, Long.class, documentId, tenantId, collectionId, seqNo, content, page,
            embedding == null ? null : toVectorLiteral(embedding), embeddingModel,
            level == null ? "leaf" : level, kind == null ? "text" : kind, parentId);
        return id == null ? -1 : id;
    }

    /** 兼容旧签名 */
    public void insertChunk(long documentId, long tenantId, int seqNo, String content,
                            Integer page, float[] embedding, String embeddingModel) {
        insertChunkFull(documentId, tenantId, null, seqNo, content, page, embedding, embeddingModel, "leaf", "text", null);
    }

    public List<Map<String, Object>> search(long tenantId, float[] queryVector, int topK, List<Long> collectionIds) {
        String vec = toVectorLiteral(queryVector);
        String colFilter = collectionFilter(collectionIds);
        return jdbc.queryForList("""
            SELECT c.id AS chunk_id, c.document_id, c.seq_no, c.content, c.page, c.parent_id, c.chunk_level, c.chunk_kind,
                   d.title, d.source, col.code AS collection_code,
                   1 - (c.embedding <=> CAST(? AS vector)) AS score
            FROM kb_chunk c
            JOIN kb_document d ON d.id = c.document_id
            LEFT JOIN kb_collection col ON col.id = c.collection_id
            WHERE c.tenant_id = ? AND d.status = 'READY'
              AND c.chunk_level = 'leaf' AND c.embedding IS NOT NULL
              %s
            ORDER BY c.embedding <=> CAST(? AS vector)
            LIMIT ?
            """.formatted(colFilter), vec, tenantId, vec, topK);
    }

    public List<Map<String, Object>> search(long tenantId, float[] queryVector, int topK) {
        return search(tenantId, queryVector, topK, null);
    }

    public List<Map<String, Object>> searchSparse(long tenantId, String query, int topK, double minScore,
                                                  List<Long> collectionIds) {
        String colFilter = collectionFilter(collectionIds);
        return jdbc.queryForList("""
            SELECT c.id AS chunk_id, c.document_id, c.seq_no, c.content, c.page, c.parent_id, c.chunk_level, c.chunk_kind,
                   d.title, d.source, col.code AS collection_code,
                   word_similarity(?, c.content) AS score
            FROM kb_chunk c
            JOIN kb_document d ON d.id = c.document_id
            LEFT JOIN kb_collection col ON col.id = c.collection_id
            WHERE c.tenant_id = ? AND d.status = 'READY' AND c.chunk_level = 'leaf'
              AND word_similarity(?, c.content) >= ?
              %s
            ORDER BY score DESC
            LIMIT ?
            """.formatted(colFilter), query, tenantId, query, minScore, topK);
    }

    public List<Map<String, Object>> searchSparse(long tenantId, String query, int topK, double minScore) {
        return searchSparse(tenantId, query, topK, minScore, null);
    }

    /**
     * 真全文检索：CJK 插空 + simple tsvector + ts_rank_cd（BM25 风格排序）。
     */
    public List<Map<String, Object>> searchBm25(long tenantId, String query, int topK, List<Long> collectionIds) {
        String colFilter = collectionFilter(collectionIds);
        return jdbc.queryForList("""
            SELECT c.id AS chunk_id, c.document_id, c.seq_no, c.content, c.page, c.parent_id, c.chunk_level, c.chunk_kind,
                   d.title, d.source, col.code AS collection_code,
                   ts_rank_cd(c.content_tsv, plainto_tsquery('simple', mag_cjk_space(?))) AS score
            FROM kb_chunk c
            JOIN kb_document d ON d.id = c.document_id
            LEFT JOIN kb_collection col ON col.id = c.collection_id
            WHERE c.tenant_id = ? AND d.status = 'READY' AND c.chunk_level = 'leaf'
              AND c.content_tsv @@ plainto_tsquery('simple', mag_cjk_space(?))
              %s
            ORDER BY score DESC
            LIMIT ?
            """.formatted(colFilter), query, tenantId, query, topK);
    }

    public Map<String, Object> getChunkById(long tenantId, long chunkId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            SELECT id, document_id, seq_no, content, page, parent_id, chunk_level, chunk_kind
            FROM kb_chunk WHERE tenant_id = ? AND id = ?
            """, tenantId, chunkId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 图 RAG：同文档邻接 leaf（seq_no 落在 [center±window]），带文档元数据。
     */
    public List<Map<String, Object>> neighborLeaves(long tenantId, long documentId, int centerSeq,
                                                    int window, Long excludeChunkId) {
        int w = Math.max(0, window);
        return jdbc.queryForList("""
            SELECT c.id AS chunk_id, c.document_id, c.seq_no, c.content, c.page, c.parent_id, c.chunk_level, c.chunk_kind,
                   d.title, d.source, col.code AS collection_code,
                   0.35 AS score
            FROM kb_chunk c
            JOIN kb_document d ON d.id = c.document_id
            LEFT JOIN kb_collection col ON col.id = c.collection_id
            WHERE c.tenant_id = ? AND d.status = 'READY' AND c.chunk_level = 'leaf'
              AND c.document_id = ?
              AND c.seq_no BETWEEN ? AND ?
              AND (? IS NULL OR c.id <> ?)
            ORDER BY c.seq_no
            """, tenantId, documentId, Math.max(0, centerSeq - w), centerSeq + w, excludeChunkId, excludeChunkId);
    }

    /**
     * 图 RAG：同一 parent 下的兄弟 leaf（parent_child 切块的局部图）。
     */
    public List<Map<String, Object>> siblingLeaves(long tenantId, long parentId, Long excludeChunkId, int limit) {
        int lim = Math.max(1, Math.min(limit, 20));
        return jdbc.queryForList("""
            SELECT c.id AS chunk_id, c.document_id, c.seq_no, c.content, c.page, c.parent_id, c.chunk_level, c.chunk_kind,
                   d.title, d.source, col.code AS collection_code,
                   0.4 AS score
            FROM kb_chunk c
            JOIN kb_document d ON d.id = c.document_id
            LEFT JOIN kb_collection col ON col.id = c.collection_id
            WHERE c.tenant_id = ? AND d.status = 'READY' AND c.chunk_level = 'leaf'
              AND c.parent_id = ?
              AND (? IS NULL OR c.id <> ?)
            ORDER BY c.seq_no
            LIMIT ?
            """, tenantId, parentId, excludeChunkId, excludeChunkId, lim);
    }

    public List<Map<String, Object>> listChunksForEmbed(long tenantId, long documentId) {
        return jdbc.queryForList("""
            SELECT seq_no, content FROM kb_chunk
            WHERE tenant_id = ? AND document_id = ? AND chunk_level = 'leaf'
            ORDER BY seq_no
            """, tenantId, documentId);
    }

    public void updateChunkEmbedding(long tenantId, long documentId, int seqNo,
                                     float[] embedding, String embeddingModel) {
        jdbc.update("""
            UPDATE kb_chunk SET embedding = CAST(? AS vector), embedding_model = ?
            WHERE tenant_id = ? AND document_id = ? AND seq_no = ?
            """, toVectorLiteral(embedding), embeddingModel, tenantId, documentId, seqNo);
    }

    public void updateDocumentEmbeddingModel(long tenantId, long documentId, String embeddingModel) {
        jdbc.update("UPDATE kb_document SET embedding_model = ?, updated_at = NOW() WHERE tenant_id = ? AND id = ?",
            embeddingModel, tenantId, documentId);
    }

    public List<Map<String, Object>> listChunks(long tenantId, long documentId) {
        return jdbc.queryForList("""
            SELECT seq_no, page, content, LENGTH(content) AS char_count, chunk_level, chunk_kind, parent_id
            FROM kb_chunk WHERE tenant_id = ? AND document_id = ?
            ORDER BY seq_no
            """, tenantId, documentId);
    }

    // ---------- 任务 ----------

    public long insertTask(long tenantId) {
        Long id = jdbc.queryForObject(
            "INSERT INTO kb_ingest_task (tenant_id, status) VALUES (?, 'PENDING') RETURNING id",
            Long.class, tenantId);
        return id == null ? -1 : id;
    }

    public void updateTaskStatus(long taskId, String status) {
        jdbc.update("UPDATE kb_ingest_task SET status = ? WHERE id = ?", status, taskId);
    }

    public void finishTask(long taskId, String status, Integer chunkCount, String error, int durationMs) {
        finishTask(taskId, status, chunkCount, error, durationMs, null);
    }

    public void finishTask(long taskId, String status, Integer chunkCount, String error, int durationMs,
                           Long documentId) {
        jdbc.update("""
            UPDATE kb_ingest_task SET status = ?, chunk_count = ?, error_msg = ?, duration_ms = ?, finished_at = NOW(),
                document_id = COALESCE(?, document_id)
            WHERE id = ?
            """, status, chunkCount, error, durationMs, documentId, taskId);
    }

    public Map<String, Object> getTask(long tenantId, long taskId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT id, tenant_id, document_id, status, chunk_count, error_msg, duration_ms, created_at, finished_at FROM kb_ingest_task WHERE tenant_id = ? AND id = ?",
            tenantId, taskId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static String collectionFilter(List<Long> collectionIds) {
        if (collectionIds == null || collectionIds.isEmpty()) {
            return "";
        }
        String in = collectionIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        return " AND c.collection_id IN (" + in + ") ";
    }

    private static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10);
        sb.append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }
}
