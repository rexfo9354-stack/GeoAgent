package org.mag.mcp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;

/**
 * MAG MCP Server：不连业务库、不持网关密钥；工具转发 mag-server。
 */
@SpringBootApplication(exclude = {
    DataSourceAutoConfiguration.class,
    HibernateJpaAutoConfiguration.class
})
public class MagMcpServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MagMcpServerApplication.class, args);
    }
}
