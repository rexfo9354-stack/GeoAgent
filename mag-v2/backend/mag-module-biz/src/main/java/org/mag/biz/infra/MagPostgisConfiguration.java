package org.mag.biz.infra;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * PostGIS 空间库装配（移植 ruoyi-mag MagPostgisConfiguration，旁路副本定位：
 * MySQL 唯一事实源 → 单向同步 → PostgreSQL/PostGIS 空间副本，本服务只读 + API 触发同步）。
 *
 * <p>v2 适配：不暴露 DataSource bean（避免与主数据源自动装配产生歧义），
 * Hikari 池由 magPostgisJdbc 内部持有；lazy 初始化，容器未起时启动不受阻。
 * 开关与旧系统同名同键：mag.stream.postgis-enabled=true 时装配。</p>
 *
 * @author mag-v2
 */
@Configuration
@ConditionalOnProperty(prefix = "mag.stream", name = "postgis-enabled", havingValue = "true")
public class MagPostgisConfiguration {

    @Value("${mag.stream.postgis-jdbc-url:jdbc:postgresql://127.0.0.1:5433/mag_gis}")
    private String jdbcUrl;

    @Value("${mag.stream.postgis-username:mag}")
    private String username;

    @Value("${mag.stream.postgis-password:mag123456}")
    private String password;

    @Bean(name = "magPostgisJdbc")
    public JdbcTemplate magPostgisJdbc() {
        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl(jdbcUrl);
        ds.setUsername(username);
        ds.setPassword(password);
        ds.setMaximumPoolSize(4);
        return new JdbcTemplate(ds);
    }

    @Bean
    public MagPostgisSpatialService magPostgisSpatialService(JdbcTemplate magPostgisJdbc) {
        return new MagPostgisSpatialService(magPostgisJdbc);
    }
}
