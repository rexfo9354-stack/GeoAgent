package org.mag.alarmsvc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * 告警服务：/mag/alarm、/mag/audit。
 * /mag/audit/bootstrap 与看板、Agent 工具只读留在 mag-server。
 */
@SpringBootApplication
@ComponentScan(
    basePackages = "org.mag",
    excludeFilters = {
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.security\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.framework\\.oss\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.device\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.spatial\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.biz\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.product\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.stream\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.system\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.workflow\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.openapi\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.gen\\..*")
    }
)
public class MagAlarmServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagAlarmServiceApplication.class, args);
    }
}
