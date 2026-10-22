package org.mag.security.datascope;

import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;

/**
 * 数据权限装配（对应旧系统 org.dromara.common.mybatis.config.MybatisPlusConfig 中数据权限相关 Bean）。
 * <p>
 * 说明：旧系统把 {@code dataPermissionInterceptor()} 作为普通方法直接加入 MyBatis-Plus 拦截器链；
 * 本项目模块依赖方向为 {@code mag-security -> mag-infra}，拦截器链装配点在 mag-infra，
 * 无法在编译期引用本模块实现，故此处把数据权限拦截器暴露为 {@code InnerInterceptor} Bean，
 * 由 {@code MybatisPlusConfig} 通过扩展点收集并置于分页插件之前（保持旧系统装配顺序）。
 *
 * @author mag-v2
 */
@Configuration
public class DataPermissionConfig {

    /**
     * 数据权限拦截器：由 MybatisPlusConfig 的 InnerInterceptor 扩展点收集。
     */
    @Bean
    public InnerInterceptor plusDataPermissionInterceptor() {
        return new PlusDataPermissionInterceptor();
    }

    /**
     * 数据权限切面处理器：把 Mapper 方法上的 {@code @DataPermission} 注解写入 ThreadLocal，
     * 供 {@link PlusDataPermissionInterceptor} 消费。
     */
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    public DataPermissionPointcutAdvisor dataPermissionPointcutAdvisor() {
        return new DataPermissionPointcutAdvisor();
    }

}
