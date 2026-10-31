package org.mag.prodsvc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * 产品在线 API。算法认领仍在 mag-product-worker。
 * /mag/data/bootstrap、/mag/datasource/bootstrap、/mag/production/bootstrap、/mag/python/bootstrap 留在 mag-server。
 */
@SpringBootApplication
@ComponentScan(
    basePackages = "org.mag",
    excludeFilters = {
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.security\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.framework\\.oss\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.device\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.spatial\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.stream\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.biz\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.system\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.workflow\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.openapi\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.gen\\..*")
    }
)
public class MagProductServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagProductServiceApplication.class, args);
    }
}
