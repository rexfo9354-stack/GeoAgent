package org.mag.teleworker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

/**
 * 遥测消费 Worker：只跑 Outbox 落库。HTTP ingest 在 mag-stream-service。
 */
@SpringBootApplication
@ComponentScan(
    basePackages = "org.mag",
    excludeFilters = {
        @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = RestController.class),
        @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = Controller.class)
    }
)
public class MagTelemetryWorkerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagTelemetryWorkerApplication.class, args);
    }
}
