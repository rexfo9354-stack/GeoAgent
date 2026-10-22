package org.mag.infra.tenant;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 多租户配置（{@code mag.tenant.*}）。
 *
 * @author mag-v2
 */
@Data
@ConfigurationProperties(prefix = "mag.tenant")
public class MagTenantProperties {

    /** 是否启用租户行级隔离（默认启用）。关闭后所有表均不拼接 tenant_id 条件。 */
    private boolean enabled = true;

    /**
     * 默认租户 ID（未登录 / 非 Web 线程的回退值）。
     * <p>本部署为单租户，{@code mag_tenant} 仅 default=1，故默认取 1。</p>
     */
    private Long defaultTenantId = 1L;

    /**
     * 额外忽略表（逗号分隔，不区分大小写）。
     * <p>默认已忽略所有【不含 tenant_id 列】的表；此项用于在保留列的情况下
     * 额外豁免个别表（例如第三方引擎复杂 SQL 不宜改写时）。</p>
     */
    private String ignoreTables = "";
}
