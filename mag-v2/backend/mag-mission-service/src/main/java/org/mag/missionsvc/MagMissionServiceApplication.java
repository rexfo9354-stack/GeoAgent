package org.mag.missionsvc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * 任务服务：暴露 mission/plan/回执 API，并运行 DispatchWorker。
 * 排除设备/空间/安全登录等外域 HTTP 面（服务仍可注入其非 Controller Bean）。
 */
@SpringBootApplication
@ComponentScan(
    basePackages = "org.mag",
    excludeFilters = {
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.device\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.spatial\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.security\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.framework\\.oss\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.product\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.stream\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.biz\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.system\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.workflow\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.openapi\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.gen\\..*")
    }
)
public class MagMissionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagMissionServiceApplication.class, args);
    }
}
