package com.tiktok.ai

import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.cloud.client.discovery.EnableDiscoveryClient
import org.springframework.scheduling.annotation.EnableScheduling

@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
class AiServiceApplication

fun main(args: Array<String>) {
    SpringApplication.run(AiServiceApplication::class.java, *args)
}
