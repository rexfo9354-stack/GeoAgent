package org.mag.productworker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

/**
 * 产品算法 Worker 启动类（阶段1 #5）。
 *
 * <p>扫描 {@code org.mag} 以复用 product/infra/security 装配，但排除所有 HTTP 控制器——
 * 在线 API 在 mag-product-service，本进程只认领并执行 {@code prod_job}。</p>
 */
@SpringBootApplication
@ComponentScan(
    basePackages = "org.mag",
    excludeFilters = {
        @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = RestController.class),
        @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = Controller.class)
    }
)
public class MagProductWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagProductWorkerApplication.class, args);
    }
}
