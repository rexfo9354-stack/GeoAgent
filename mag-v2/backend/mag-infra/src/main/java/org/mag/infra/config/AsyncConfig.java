package org.mag.infra.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步执行装配：{@code @EnableAsync} + 有界线程池。
 *
 * <p><b>修复的缺陷</b>：此前全仓无 {@code @EnableAsync}，导致散落的 {@code @Async}
 * （操作日志、登录日志、在线用户清理）实为同步空转，与注解语义及上游设计不符。
 * 此处统一装配异步执行器，使这些方法真正异步。</p>
 *
 * <p><b>proxyTargetClass=true</b>：强制 CGLIB 代理。部分 {@code @Async} 目标类同时承载
 * {@code @EventListener}（如 {@code SysLoginInfoServiceImpl.recordLoginInfo}），
 * 方法未暴露在接口上，JDK 动态代理会因找不到方法而在启动期失败。</p>
 *
 * <p><b>线程池策略</b>：有界队列 + {@link ThreadPoolExecutor.CallerRunsPolicy}
 * ——队列满时回退到调用线程执行（不丢任务、不无限堆积），并随应用优雅停机排空。</p>
 *
 * @author mag-v2
 */
@Configuration
@EnableAsync(proxyTargetClass = true)
public class AsyncConfig implements AsyncConfigurer {

    @Bean("magAsyncExecutor")
    public ThreadPoolTaskExecutor magAsyncExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(2000);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("mag-async-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    @Override
    public Executor getAsyncExecutor() {
        return magAsyncExecutor();
    }
}
