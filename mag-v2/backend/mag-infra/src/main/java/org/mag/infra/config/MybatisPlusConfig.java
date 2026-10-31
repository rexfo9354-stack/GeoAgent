package org.mag.infra.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FullyQualifiedAnnotationBeanNameGenerator;

import java.util.List;

/**
 * MyBatis-Plus 装配：分页插件 + 数据面扩展插件 + Mapper 扫描。
 *
 * @author mag-v2
 */
@Slf4j
@Configuration
// 全限定名作为 Mapper bean 名：项目内 Mapper 均按类型注入（无 @Qualifier/@Resource/getBean 名字查找）。
@MapperScan(basePackages = {"org.mag.domain.mapper", "org.mag.device.mapper", "org.mag.mission.mapper",
        "org.mag.product.mapper", "org.mag.spatial.mapper", "org.mag.stream.domain.mapper",
        "org.mag.framework.mybatis.mapper",
        "org.mag.system.mapper", "org.mag.gen.mapper", "org.mag.workflow.mapper", "org.mag.biz.mapper",
        "org.mag.stream.mapper", "org.mag.openapi.mapper", "org.mag.agent.mapper",
        "org.mag.agent.dify"},
        nameGenerator = FullyQualifiedAnnotationBeanNameGenerator.class)
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor(ObjectProvider<InnerInterceptor> innerInterceptors) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 扩展数据面插件（数据权限 / 租户行级隔离）先于分页装配：
        // 两者都必须在分页前改写 WHERE，否则分页 count SQL 基于未过滤语句生成，total 会失真。
        // 因模块依赖方向为 mag-security -> mag-infra，此处仅依赖 mybatis-plus 的 InnerInterceptor 接口，
        // 具体实现由上层模块提供（数据权限在 mag-security，租户在 mag-infra 自身）。
        List<InnerInterceptor> collected = innerInterceptors.orderedStream().toList();
        log.info("MybatisPlusConfig: InnerInterceptor 扩展点收集 {} 个 -> {}",
            collected.size(),
            collected.stream().map(i -> i.getClass().getSimpleName()).toList());
        collected.forEach(interceptor::addInnerInterceptor);
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}
