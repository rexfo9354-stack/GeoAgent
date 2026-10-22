package org.mag.framework.core.utils;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Spring 工具类（对应旧系统 SpringUtils；自建实现，
 * 不依赖 hutool-extra / SpringBoot 3.4 Threading API）。
 * <p>
 * 与旧系统（hutool {@code SpringUtil}）一致实现 {@link BeanFactoryPostProcessor}：
 * 在任何常规 Bean 实例化之前的 BeanFactoryPostProcessor 阶段即持有 BeanFactory，
 * 使 {@link #getBeanFactory()} 供数据权限 SpEL 的 {@code BeanFactoryResolver} 在
 * 启动早期即可安全取用（否则该 Bean 构造期会取到 null）。
 *
 * @author mag-v2
 */
@Component
public final class SpringUtils implements BeanFactoryPostProcessor, ApplicationContextAware {

    private static ConfigurableListableBeanFactory beanFactory;

    private static ApplicationContext applicationContext;

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
        SpringUtils.beanFactory = beanFactory;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        SpringUtils.applicationContext = applicationContext;
    }

    public static ApplicationContext getApplicationContext() {
        return applicationContext;
    }

    /**
     * 获取 spring 上下文
     */
    public static ApplicationContext context() {
        return applicationContext;
    }

    /**
     * 获取 BeanFactory（供 SpEL 表达式的 BeanFactoryResolver 解析 {@code @beanName} 引用）。
     * <p>
     * 由 {@link #postProcessBeanFactory} 在容器早期注入，早于任何常规 Bean 实例化。
     */
    public static BeanFactory getBeanFactory() {
        return beanFactory;
    }

    @SuppressWarnings("unchecked")
    public static <T> T getBean(Class<T> clazz) {
        return applicationContext.getBean(clazz);
    }

    @SuppressWarnings("unchecked")
    public static <T> T getBean(String name) {
        return (T) applicationContext.getBean(name);
    }

    public static boolean containsBean(String name) {
        return applicationContext.containsBean(name);
    }

    public static boolean isSingleton(String name) {
        return applicationContext.isSingleton(name);
    }

    public static Class<?> getType(String name) {
        return applicationContext.getType(name);
    }

    public static String[] getAliases(String name) {
        return applicationContext.getAliases(name);
    }

    /**
     * 获取配置属性
     */
    public static String getProperty(String key) {
        Environment env = applicationContext.getEnvironment();
        return env == null ? null : env.getProperty(key);
    }

    /**
     * 获取 aop 代理对象
     */
    @SuppressWarnings("unchecked")
    public static <T> T getAopProxy(T invoker) {
        return (T) getBean(invoker.getClass());
    }
}