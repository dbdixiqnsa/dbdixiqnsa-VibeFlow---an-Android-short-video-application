package com.tiktok.interact.config

import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.cache.CacheManager
import org.springframework.cache.annotation.EnableCaching
import org.springframework.cache.caffeine.CaffeineCacheManager
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableAsync
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * 缓存配置：使用 Caffeine 作为 CacheManager
 * Spring Cloud LoadBalancer 会使用可用的 CacheManager 来缓存服务实例信息，Caffeine 更适合生产。
 */
@Configuration
@EnableCaching
@EnableAsync
open class CacheConfig {

    @Bean
    open fun cacheManager(): CacheManager {
        val caffeine = Caffeine.newBuilder()
            .initialCapacity(200)
            .maximumSize(10000)
            .expireAfterWrite(10, TimeUnit.MINUTES)

        val manager = CaffeineCacheManager()
        manager.setCaffeine(caffeine)
        return manager
    }

    /**
     * 异步任务执行器，用于处理 @Async 注解的方法
     */
    @Bean(name = ["taskExecutor"])
    open fun taskExecutor(): Executor {
        val executor = ThreadPoolTaskExecutor()
        executor.corePoolSize = 4
        executor.maxPoolSize = 16
        executor.queueCapacity = 100
        executor.threadNamePrefix = "async-"
        executor.setWaitForTasksToCompleteOnShutdown(true)
        executor.setAwaitTerminationSeconds(60)
        executor.initialize()
        return executor
    }
}

