package com.tiktok.common.config

import org.springframework.cloud.client.discovery.EnableDiscoveryClient
import org.springframework.context.annotation.Configuration

/**
 * Nacos配置类
 * 统一配置服务发现和注册
 */
@Configuration
@EnableDiscoveryClient
open class NacosConfig
