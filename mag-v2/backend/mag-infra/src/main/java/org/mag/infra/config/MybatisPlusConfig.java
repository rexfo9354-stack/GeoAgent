package org.mag.infra.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FullyQualifiedAnnotationBeanNameGenerator;

/**
 * MyBatis-Plus 装配：分页插�?+ 数据面扩展插�?+ Mapper 扫描�? *
 * @author mag-v2
 */
@Configuration
// 全限定名作为 Mapper bean 名：项目内 Mapper 均按类型注入（无 @Qualifier/@Resource/getBean 名字查找）。
@MapperScan(basePackages = {"org.mag.domain.mapper", "org.mag.system.mapper", "org.mag.gen.mapper", "org.mag.workflow.mapper", "org.mag.biz.mapper", "org.mag.stream.mapper", "org.mag.openapi.mapper"},
        nameGenerator = FullyQualifiedAnnotationBeanNameGenerator.class)
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor(ObjectProvider<InnerInterceptor> innerInterceptors) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 扩展数据面插件（当前唯一实现：mag-security �?PlusDataPermissionInterceptor 数据权限）先于分页装配：
        // 数据权限必须在分页前改写 WHERE，否则分�?count SQL 基于未过滤语句生成，total 会失真�?        // 因模块依赖方向为 mag-security -> mag-infra，此处仅依赖 mybatis-plus �?InnerInterceptor 接口，实现由上层模块提供�?        innerInterceptors.orderedStream().forEach(interceptor::addInnerInterceptor);
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}