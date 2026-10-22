package org.mag.infra.tenant;

import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link MagTenantLineHandler} 单元测试：取值优先级（TenantContext → 登录态 → 默认租户）、
 * 忽略表策略（含故障安全：清单载入失败 → 全部忽略）、额外豁免表。
 *
 * <p>背景：2026-10-22 实机排障发现 MybatisPlusConfig 装配点曾被编码乱码吞行导致
 * 本处理器从未生效——本测试锁定处理器行为语义，防范同类"装配静默失效"回归。</p>
 *
 * @author mag-v2
 */
class MagTenantLineHandlerTest {

    @SuppressWarnings("unchecked")
    private static ObjectProvider<TenantIdResolver> providerOf(TenantIdResolver resolver) {
        ObjectProvider<TenantIdResolver> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(resolver);
        return provider;
    }

    private static DataSource dsReturningTables(List<String> tables) throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection cn = mock(Connection.class);
        Statement st = mock(Statement.class);
        ResultSet rs = mock(ResultSet.class);
        when(ds.getConnection()).thenReturn(cn);
        when(cn.createStatement()).thenReturn(st);
        when(st.executeQuery(
            "SELECT LOWER(table_name) FROM information_schema.columns "
                + "WHERE table_schema = DATABASE() AND column_name = 'tenant_id'"))
            .thenReturn(rs);
        // 顺序返回表名,末尾 next() = false
        Boolean[] flips = new Boolean[tables.size() + 1];
        for (int i = 0; i < tables.size(); i++) {
            flips[i] = true;
        }
        flips[tables.size()] = false;
        when(rs.next()).thenReturn(flips[0],
            java.util.Arrays.copyOfRange(flips, 1, flips.length));
        String[] names = tables.toArray(new String[0]);
        when(rs.getString(1)).thenReturn(names[0],
            java.util.Arrays.copyOfRange(names, 1, names.length));
        return ds;
    }

    private static DataSource dsFailing() throws Exception {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new RuntimeException("connection refused"));
        return ds;
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("getTenantId 优先级①: TenantContext 请求级值最高")
    void contextWins() throws Exception {
        MagTenantLineHandler handler =
            new MagTenantLineHandler(props(7L), providerOf(() -> 2L), dsReturningTables(List.of("device")));
        TenantContext.set(3L);
        assertThat(handler.getTenantId()).isEqualTo(new LongValue(3L));
    }

    @Test
    @DisplayName("getTenantId 优先级②: 无上下文时读登录态解析器")
    void resolverFallback() throws Exception {
        MagTenantLineHandler handler =
            new MagTenantLineHandler(props(7L), providerOf(() -> 2L), dsReturningTables(List.of("device")));
        assertThat(handler.getTenantId()).isEqualTo(new LongValue(2L));
    }

    @Test
    @DisplayName("getTenantId 优先级③: 解析器抛异常 → 回退默认租户")
    void resolverThrowsFallsBackToDefault() throws Exception {
        TenantIdResolver throwing = () -> { throw new IllegalStateException("no session"); };
        MagTenantLineHandler handler =
            new MagTenantLineHandler(props(7L), providerOf(throwing), dsReturningTables(List.of("device")));
        assertThat(handler.getTenantId()).isEqualTo(new LongValue(7L));
    }

    @Test
    @DisplayName("getTenantId 优先级④: 无上下文无解析器 → 默认租户")
    void defaultTenant() throws Exception {
        MagTenantLineHandler handler =
            new MagTenantLineHandler(props(7L), providerOf(null), dsReturningTables(List.of("device")));
        assertThat(handler.getTenantId()).isEqualTo(new LongValue(7L));
    }

    @Test
    @DisplayName("ignoreTable: 含 tenant_id 的表不过滤,其余表一律忽略")
    void ignorePolicy() throws Exception {
        MagTenantLineHandler handler =
            new MagTenantLineHandler(props(1L), providerOf(null), dsReturningTables(List.of("device", "sys_user")));
        assertThat(handler.ignoreTable("device")).isFalse();
        assertThat(handler.ignoreTable("SYS_USER ")).isFalse();   // 大小写/尾空白归一
        assertThat(handler.ignoreTable("mag_dashboard")).isTrue();
        assertThat(handler.ignoreTable(null)).isTrue();
        assertThat(handler.ignoreTable("  ")).isTrue();
    }

    @Test
    @DisplayName("ignoreTable: extra-ignore 豁免含 tenant_id 列的个别表")
    void extraIgnoreWins() throws Exception {
        MagTenantProperties props = props(1L);
        props.setIgnoreTables("MagSysDictSync");
        MagTenantLineHandler handler =
            new MagTenantLineHandler(props, providerOf(null),
                dsReturningTables(List.of("device", "magsysdictsync")));
        assertThat(handler.ignoreTable("magsysdictsync")).isTrue();
        assertThat(handler.ignoreTable("device")).isFalse();
    }

    @Test
    @DisplayName("故障安全: 表清单载入失败 → 全部忽略,查询不因误加条件变空")
    void faultSafeAllIgnore() throws Exception {
        MagTenantLineHandler handler =
            new MagTenantLineHandler(props(1L), providerOf(null), dsFailing());
        assertThat(handler.ignoreTable("device")).isTrue();
        assertThat(handler.ignoreTable("sys_user")).isTrue();
        // 仍保持取值语义可用
        assertThat(handler.getTenantId()).isEqualTo(new LongValue(1L));
    }

    @Test
    @DisplayName("getTenantIdColumn 固定为 tenant_id")
    void columnConstant() throws Exception {
        MagTenantLineHandler handler =
            new MagTenantLineHandler(props(1L), providerOf(null), dsReturningTables(List.of("device")));
        assertThat(handler.getTenantIdColumn()).isEqualTo("tenant_id");
    }

    private static MagTenantProperties props(Long defaultId) {
        MagTenantProperties p = new MagTenantProperties();
        p.setDefaultTenantId(defaultId);
        return p;
    }
}
