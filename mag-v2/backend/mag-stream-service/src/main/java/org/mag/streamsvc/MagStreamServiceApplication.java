package org.mag.streamsvc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * 遥测与流在线 API。Outbox 落库仍在 mag-telemetry-worker。
 * /mag/stream/mission/reply 在任务服务；/mag/devices 快照与 /mag/monitor/bootstrap 留在 mag-server。
 */
@SpringBootApplication
@ComponentScan(
    basePackages = "org.mag",
    excludeFilters = {
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.security\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.framework\\.oss\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.device\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.spatial\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.product\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.stream\\.controller\\.MagStreamSnapshotController"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.biz\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.system\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.workflow\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.openapi\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.gen\\..*")
    }
)
public class MagStreamServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagStreamServiceApplication.class, args);
    }
}
