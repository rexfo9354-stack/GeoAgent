package org.mag.boot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * mag-server 启动装配（替代 DromaraApplication）。
 *
 * @author mag-v2
 */
@SpringBootApplication(scanBasePackages = "org.mag")
public class MagApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagApplication.class, args);
    }
}