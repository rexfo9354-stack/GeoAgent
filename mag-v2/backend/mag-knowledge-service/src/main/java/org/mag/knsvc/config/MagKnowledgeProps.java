package org.mag.knsvc.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * mag.knowledge.* 配置（compose / .env 注入）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "mag.knowledge")
public class MagKnowledgeProps {

    /** 服务间密钥（X-Mag-Knowledge-Key）；空 = fail-closed */
    private String key;

    private Embedding embedding = new Embedding();
    private Chunk chunk = new Chunk();
    private Search search = new Search();

    @Data
    public static class Embedding {
        private String baseUrl;
        private String apiKey;
        private String model;
        /** 向量维度；必须与 Flyway 中 vector(N) 一致，换模型须新迁移重建索引（§8.6） */
        private int dim = 768;
        private int timeoutSeconds = 60;
    }

    @Data
    public static class Chunk {
        /** sentence | semantic | parent_child */
        private String strategy = "parent_child";
        private int maxChars = 500;
        private int overlapChars = 80;
        /** parent_child 父窗大小 */
        private int parentMaxChars = 1500;
    }

    @Data
    public static class Search {
        private int defaultTopK = 5;
        private int maxTopK = 20;
        private int maxContentLength = 200000;

        /** 稀疏检索命中门槛：word_similarity 下限（实测匹配块约 0.31，默认 0.2） */
        private double sparseMinScore = 0.2;
        /** 混合检索每路候选数 = topK * candidateMultiplier */
        private int candidateMultiplier = 4;
        /** RRF 平滑常数（业界常用 60，越大越弱化头部排名差） */
        private int rrfK = 60;
        /** dense | sparse | bm25 | hybrid（dense+bm25+trgm RRF） */
        private String defaultMode = "hybrid";
        /** 命中 leaf 时是否展开父块正文 */
        private boolean expandParent = true;
        /**
         * 图扩展：同文档邻接 seq ± window + 同 parent 兄弟 leaf。
         * 默认关，由请求 graphExpand=true 或 mag.knowledge.search.graph-expand=true 打开。
         */
        private boolean graphExpand = false;
        /** 图扩展：同文档邻接窗口（左右各 N 个 leaf） */
        private int graphNeighborWindow = 1;
        /** 图扩展：同 parent 最多额外召回兄弟数 */
        private int graphSiblingLimit = 3;
        /** 多查询融合时每路 topK 上限倍率（相对最终 topK） */
        private int multiQueryCandidateMultiplier = 2;
    }

    /** 跨编码器重排（HTTP）；未配置则跳过，由 agent 侧 LLM 重排兜底 */
    private Rerank rerank = new Rerank();

    @Data
    public static class Rerank {
        /** none | cross_encoder（服务端）；llm 在 agent-service） */
        private String mode = "none";
        /** OpenAI 兼容或 TEI 风格重排服务，如 http://host:8080/rerank */
        private String baseUrl = "";
        private String apiKey = "";
        private String model = "bge-reranker-v2-m3";
        private int timeoutSeconds = 30;
        private int candidateK = 20;
        private int finalK = 5;
    }
}
