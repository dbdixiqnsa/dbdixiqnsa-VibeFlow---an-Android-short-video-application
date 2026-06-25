package com.tiktok.user

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.cloud.client.discovery.EnableDiscoveryClient
import org.springframework.cloud.openfeign.EnableFeignClients
import org.springframework.context.annotation.Bean
import org.springframework.scheduling.annotation.EnableScheduling
import com.alibaba.cloud.nacos.discovery.NacosDiscoveryAutoConfiguration

@SpringBootApplication(scanBasePackages = ["com.tiktok.user", "com.tiktok.common"])
@EnableDiscoveryClient
@EnableFeignClients
@EnableScheduling
open class UserServiceApplication

fun main(args: Array<String>) {
    runApplication<UserServiceApplication>(*args)
}
