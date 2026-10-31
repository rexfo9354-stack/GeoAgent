package org.mag.knsvc.service;

import lombok.extern.slf4j.Slf4j;
import org.mag.common.core.exception.ServiceException;
import org.mag.knsvc.rag.MagVectorStore;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 异步入库：先落 kb_ingest_task（PENDING）并立即返回 taskId；后台复用
 * {@link MagKnowledgeService#ingest} 全链路。通过 {@code @Lazy} 自注入保证 {@code @Async} 走代理。
 */
@Slf4j
@Service
public class MagKnowledgeAsyncService {

    private final MagKnowledgeService knowledgeService;
    private final MagVectorStore store;
    private final MagKnowledgeAsyncService self;

    public MagKnowledgeAsyncService(MagKnowledgeService knowledgeService,
                                    MagVectorStore store,
                                    @Lazy MagKnowledgeAsyncService self) {
        this.knowledgeService = knowledgeService;
        this.store = store;
        this.self = self;
    }

    public Map<String, Object> submitIngest(Long tenantId, String title, String source, String docType,
                                            String content, String createdBy) {
        return submitIngest(tenantId, title, source, docType, content, createdBy, null, null);
    }

    public Map<String, Object> submitIngest(Long tenantId, String title, String source, String docType,
                                            String content, String createdBy,
                                            String collectionCode, String chunkStrategy) {
        if (tenantId == null) {
            throw new ServiceException("tenantId 不能为空");
        }
        if (title == null || title.isBlank()) {
            throw new ServiceException("title 不能为空");
        }
        if (content == null || content.isBlank()) {
            throw new ServiceException("content 不能为空");
        }
        String effCollection = collectionCode == null || collectionCode.isBlank() ? "default" : collectionCode;
        long taskId = store.insertTask(tenantId);
        self.executeIngestAsync(tenantId, title.trim(), source, docType, content, createdBy,
            effCollection, chunkStrategy, taskId);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("taskId", taskId);
        vo.put("status", "PENDING");
        vo.put("message", "任务已提交，异步执行中（完成后见文档列表）");
        vo.put("collectionCode", effCollection);
        return vo;
    }

    @Async
    public CompletableFuture<Void> executeIngestAsync(Long tenantId, String title, String source,
                                                      String docType, String content, String createdBy,
                                                      String collectionCode, String chunkStrategy,
                                                      long taskId) {
        try {
            Map<String, Object> r = knowledgeService.ingest(tenantId, title, source, docType, content, createdBy,
                collectionCode, chunkStrategy, taskId);
            log.info("async ingest ok tenant={} doc={} task={}", tenantId, r.get("documentId"), r.get("taskId"));
        } catch (Exception e) {
            log.warn("async ingest failed tenant={} title={} task={}: {}", tenantId, title, taskId, e.getMessage());
            // ingest 内部已 finishTask；若异常发生在进入 ingest 之前则兜底
            try {
                Map<String, Object> t = store.getTask(tenantId, taskId);
                if (t != null && "PENDING".equals(String.valueOf(t.get("status")))) {
                    store.finishTask(taskId, "FAILED", 0,
                        e.getMessage() == null ? "async ingest failed" : e.getMessage(), 0);
                }
            } catch (Exception ignore) {
                // 留痕失败不二次抛
            }
        }
        return CompletableFuture.completedFuture(null);
    }
}
