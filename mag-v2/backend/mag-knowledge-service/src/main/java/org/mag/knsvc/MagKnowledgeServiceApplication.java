package org.mag.knsvc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 阶段2 知识服务：独立 pgvector 库 mag_knowledge。
 * 职责：文档入库（分块 + 向量化）/ 租户过滤检索 / 引用；X-Mag-Knowledge-Key 鉴权 fail-closed。
 * 阶段3：@EnableAsync 支持异步入库任务。
 */
@EnableAsync
@SpringBootApplication
public class MagKnowledgeServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagKnowledgeServiceApplication.class, args);
    }
}
