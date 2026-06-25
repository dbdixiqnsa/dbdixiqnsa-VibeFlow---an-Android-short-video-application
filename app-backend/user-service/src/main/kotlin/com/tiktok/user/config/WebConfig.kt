package com.tiktok.user.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

/**
 * Web配置类
 */
@Configuration
open class WebConfig(
    @Value("\${security.cors.allowed-origins:http://localhost:3000,http://localhost:8080,http://localhost:8081,*}")
    private val allowedOrigins: String
) : WebMvcConfigurer {

    /**
     * 配置CORS跨域访问
     */
    override fun addCorsMappings(registry: CorsRegistry) {
        registry.addMapping("/**")
            .allowedOrigins(*allowedOrigins.split(",").toTypedArray())
            .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
            .allowedHeaders("*")
            .allowCredentials(true)
            .maxAge(3600)
    }
}
