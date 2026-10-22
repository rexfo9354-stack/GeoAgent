package org.mag.infra.tenant;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.springframework.beans.factory.ObjectProvider;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 租户行级隔离处理器：MyBatis-Plus {@code TenantLineInnerInterceptor} 的取值与忽略表策略。
 *
 * <p><b>忽略表策略</b>：启动时从 {@code information_schema.columns} 动态载入「含 tenant_id 列的表」，
 * 仅对这些表拼接 {@code tenant_id = ?}；其余表（字典/菜单/审计/遥测/定时任务等）一律忽略。
 * 这样既避免硬编码 141 张表清单，也避免对无租户列表误加条件导致查询为空。</p>
 *
 * <p><b>故障安全</b>：表清单载入失败时退化为「全部忽略」——宁可不隔离，也不能让整站查询变空。</p>
 *
 * <p><b>取值优先级</b>：{@link TenantContext}（请求级，由安全模块写入）→ {@link TenantIdResolver}
 * （登录态）→ {@link MagTenantProperties#getDefaultTenantId()}。</p>
 *
 * @author mag-v2
 */
@Slf4j
public class MagTenantLineHandler implements TenantLineHandler {

    private final MagTenantProperties properties;
    private final ObjectProvider<TenantIdResolver> resolverProvider;
    private final Set<String> tenantTables;

    public MagTenantLineHandler(MagTenantProperties properties,
                                ObjectProvider<TenantIdResolver> resolverProvider,
                                DataSource dataSource) {
        this.properties = properties;
        this.resolverProvider = resolverProvider;
        this.tenantTables = loadTenantTables(dataSource);
        log.info("租户行级隔离启用: 含 tenant_id 的表 {} 张, 默认租户={}, 额外忽略={}",
            tenantTables.size(), properties.getDefaultTenantId(),
            properties.getIgnoreTables() == null || properties.getIgnoreTables().isBlank()
                ? "无" : properties.getIgnoreTables());
    }

    @Override
    public Expression getTenantId() {
        Long tenantId = TenantContext.get();
        if (tenantId == null) {
            TenantIdResolver resolver = resolverProvider.getIfAvailable();
            if (resolver != null) {
                try {
                    tenantId = resolver.currentTenantId();
                } catch (Exception e) {
                    log.debug("解析登录租户失败, 回退默认租户: {}", e.getMessage());
                }
            }
        }
        if (tenantId == null) {
            tenantId = properties.getDefaultTenantId();
        }
        return new LongValue(tenantId);
    }

    @Override
    public String getTenantIdColumn() {
        return "tenant_id";
    }

    @Override
    public boolean ignoreTable(String tableName) {
        if (tableName == null || tableName.isBlank()) {
            return true;
        }
        String name = tableName.trim().toLowerCase(Locale.ROOT);
        String extra = properties.getIgnoreTables();
        if (extra != null && !extra.isBlank()) {
            for (String item : extra.split(",")) {
                if (name.equals(item.trim().toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return !tenantTables.contains(name);
    }

    private static Set<String> loadTenantTables(DataSource dataSource) {
        Set<String> tables = new HashSet<>();
        String sql = "SELECT LOWER(table_name) FROM information_schema.columns "
            + "WHERE table_schema = DATABASE() AND column_name = 'tenant_id'";
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                tables.add(rs.getString(1));
            }
        } catch (Exception e) {
            log.error("载入租户表清单失败, 租户隔离将不生效(全部忽略): {}", e.getMessage());
        }
        return tables;
    }
}
