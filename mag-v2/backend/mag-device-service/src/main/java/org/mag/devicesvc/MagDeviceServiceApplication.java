package org.mag.devicesvc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * 设备服务：暴露 /mag/device、/mag/group、/mag/gw、/mag/cert。
 * 登录、/mag/device/bootstrap 与遥测快照 /mag/devices 留在 mag-server。
 */
@SpringBootApplication
@ComponentScan(
    basePackages = "org.mag",
    excludeFilters = {
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.security\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.framework\\.oss\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.spatial\\.controller\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.product\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.stream\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.biz\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.system\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.workflow\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.openapi\\..*"),
        @ComponentScan.Filter(type = FilterType.REGEX, pattern = "org\\.mag\\.gen\\..*")
    }
)
public class MagDeviceServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagDeviceServiceApplication.class, args);
    }
}
