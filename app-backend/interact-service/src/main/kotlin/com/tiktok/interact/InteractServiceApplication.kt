package com.tiktok.interact

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.cloud.client.discovery.EnableDiscoveryClient
import com.alibaba.cloud.nacos.discovery.NacosDiscoveryAutoConfiguration
import org.springframework.cloud.openfeign.EnableFeignClients
import org.springframework.scheduling.annotation.EnableAsync

/**
 * 互动服务启动类
 */
@SpringBootApplication(scanBasePackages = ["com.tiktok.interact", "com.tiktok.common"])
@EnableDiscoveryClient
@EnableFeignClients
@EnableAsync
open class InteractServiceApplication

fun main(args: Array<String>) {
    runApplication<InteractServiceApplication>(*args)
}
