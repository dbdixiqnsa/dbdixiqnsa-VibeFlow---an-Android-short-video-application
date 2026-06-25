package com.tiktok.mall

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.cloud.client.discovery.EnableDiscoveryClient
import org.springframework.scheduling.annotation.EnableScheduling
import org.slf4j.LoggerFactory
import org.springframework.boot.CommandLineRunner
import org.springframework.context.ApplicationContext
import org.springframework.context.annotation.Bean

/**
 * 商城微服务启动类
 */
@SpringBootApplication(scanBasePackages = ["com.tiktok.mall", "com.tiktok.common"])
@EnableDiscoveryClient
@EnableScheduling
open class MallServiceApplication

fun main(args: Array<String>) {
    // 启动商城微服务
    runApplication<MallServiceApplication>(*args)
}

private val logger = LoggerFactory.getLogger(MallServiceApplication::class.java)

@Bean
fun diagnoseBeans(context: ApplicationContext): CommandLineRunner {
    return CommandLineRunner {
        // Print all bean names
        logger.info("=== ALL SPRING BEANS ===")
        val beanNames = context.beanDefinitionNames.sorted()
        logger.info("Total beans: ${beanNames.size}")
        beanNames.forEach { name ->
            logger.info("  Bean: $name")
        }
        logger.info("=== END SPRING BEANS ===")

        // Check specific repositories and services
        try {
            val cartRepoBeans = context.getBeansOfType(com.tiktok.mall.repository.CartRepository::class.java)
            logger.info("Diagnose: CartRepository beans found: ${cartRepoBeans.keys}")
        } catch (e: Exception) {
            logger.warn("Diagnose: error checking CartRepository beans", e)
        }
        try {
            val orderRepoBeans = context.getBeansOfType(com.tiktok.mall.repository.OrderRepository::class.java)
            logger.info("Diagnose: OrderRepository beans found: ${orderRepoBeans.keys}")
        } catch (e: Exception) {
            logger.warn("Diagnose: error checking OrderRepository beans", e)
        }
        try {
            val orderServiceBeans = context.getBeansOfType(com.tiktok.mall.service.OrderService::class.java)
            logger.info("Diagnose: OrderService beans found: ${orderServiceBeans.keys}")
        } catch (e: Exception) {
            logger.warn("Diagnose: error checking OrderService beans", e)
        }
    }
}
