package com.tiktok.chat

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.runApplication
import org.springframework.cloud.openfeign.EnableFeignClients
import org.springframework.context.annotation.Configuration
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.scheduling.annotation.EnableAsync

/**
 * 聊天服务主启动类
 * 提供WebSocket实时聊天功能
 */
@SpringBootApplication(scanBasePackages = ["com.tiktok.chat", "com.tiktok.common"])
@EntityScan(basePackages = ["com.tiktok.chat.entity"])
@EnableFeignClients
@EnableAsync
@EnableJpaRepositories(basePackages = ["com.tiktok.chat.repository"])
open class ChatServiceApplication

fun main(args: Array<String>) {
    runApplication<ChatServiceApplication>(*args)
}