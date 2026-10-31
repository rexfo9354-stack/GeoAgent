package org.mag.agentsvc;

import org.mag.agentsvc.retry.MagRetryProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Agent Service（阶段3）：不连接 ry-vue，不持有网关密钥。
 */
@SpringBootApplication(exclude = {
    DataSourceAutoConfiguration.class,
    HibernateJpaAutoConfiguration.class
})
@EnableConfigurationProperties(MagRetryProperties.class)
public class MagAgentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagAgentServiceApplication.class, args);
    }
}
