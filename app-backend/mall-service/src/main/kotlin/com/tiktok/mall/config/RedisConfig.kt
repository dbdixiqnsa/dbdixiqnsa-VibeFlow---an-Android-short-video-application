package com.tiktok.mall.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import redis.clients.jedis.JedisPool
import redis.clients.jedis.JedisPoolConfig

/**
 * Redis配置类
 */
@Configuration
class RedisConfig {

    @Value("\${spring.redis.host:127.0.0.1}")
    private lateinit var host: String

    @Value("\${spring.redis.port:6379}")
    private var port: Int = 6379

    @Value("\${spring.redis.password:}")
    private var password: String? = null

    @Value("\${spring.redis.timeout:3000}")
    private var timeout: Int = 3000

    @Value("\${spring.redis.pool.max-active:50}")
    private var maxActive: Int = 50

    @Value("\${spring.redis.pool.max-idle:20}")
    private var maxIdle: Int = 20

    @Value("\${spring.redis.pool.min-idle:5}")
    private var minIdle: Int = 5

    @Bean
    fun jedisPoolConfig(): JedisPoolConfig {
        val config = JedisPoolConfig()
        config.maxTotal = maxActive
        config.maxIdle = maxIdle
        config.minIdle = minIdle
        config.maxWaitMillis = timeout.toLong()
        config.testOnBorrow = true
        config.testOnReturn = false
        config.testWhileIdle = true
        return config
    }

    @Bean
    fun jedisPool(jedisPoolConfig: JedisPoolConfig): JedisPool {
        return if (password.isNullOrEmpty()) {
            JedisPool(jedisPoolConfig, host, port, timeout)
        } else {
            JedisPool(jedisPoolConfig, host, port, timeout, password)
        }
    }
}
