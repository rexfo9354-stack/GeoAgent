package org.mag.knsvc.service;

import lombok.extern.slf4j.Slf4j;
import org.mag.knsvc.rag.MagVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 把 IGRF、地磁异常、标定规程三份资料写入对应知识集合。
 * 已有就绪文档则跳过。Embedding 服务不可用时只记日志，不阻止启动。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "mag.knowledge.seed.professional", havingValue = "true", matchIfMissing = true)
public class MagProfessionalCorpusSeeder implements ApplicationRunner {

    private static final List<Doc> DOCS = List.of(
        new Doc("igrf", "IGRF 参考场说明", "corpus/igrf.md", "igrf.md"),
        new Doc("geomag-anomaly", "地磁异常解释要点", "corpus/geomag-anomaly.md", "geomag-anomaly.md"),
        new Doc("calibration", "磁力仪标定规程", "corpus/calibration.md", "calibration.md")
    );

    private final MagKnowledgeService knowledgeService;
    private final MagVectorStore store;
    private final List<Long> tenantIds;

    public MagProfessionalCorpusSeeder(MagKnowledgeService knowledgeService,
                                       MagVectorStore store,
                                       @Value("${mag.knowledge.seed.tenants:1}") String tenants) {
        this.knowledgeService = knowledgeService;
        this.store = store;
        this.tenantIds = parseTenants(tenants);
    }

    @Override
    public void run(ApplicationArguments args) {
        Thread worker = new Thread(this::seed, "kb-professional-seed");
        worker.setDaemon(true);
        worker.start();
    }

    private void seed() {
        for (Long tenantId : tenantIds) {
            for (Doc doc : DOCS) {
                try {
                    if (store.countReadyDocuments(tenantId, doc.collection) > 0) {
                        continue;
                    }
                    String text = StreamUtils.copyToString(
                        new ClassPathResource(doc.resource).getInputStream(), StandardCharsets.UTF_8);
                    knowledgeService.ingest(tenantId, doc.title, doc.source, "md", text, "seed", doc.collection, "flat");
                    log.info("professional corpus seeded tenant={} collection={}", tenantId, doc.collection);
                } catch (Exception e) {
                    log.warn("professional corpus seed skipped tenant={} collection={}: {}",
                        tenantId, doc.collection, e.getMessage());
                }
            }
        }
    }

    private static List<Long> parseTenants(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of(1L);
        }
        return java.util.Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(Long::parseLong)
            .filter(id -> id >= 0)
            .distinct()
            .toList();
    }

    private record Doc(String collection, String title, String resource, String source) {
    }
}
