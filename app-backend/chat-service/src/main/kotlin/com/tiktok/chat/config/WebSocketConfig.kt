package com.tiktok.chat.config

import com.tiktok.chat.websocket.ChatWebSocketHandler
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.SecurityFilterChain
import org.springframework.web.socket.config.annotation.EnableWebSocket
import org.springframework.web.socket.config.annotation.WebSocketConfigurer
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry

/**
 * WebSocket配置
 */
@Configuration
@EnableWebSocket
open class WebSocketConfig(
    private val chatWebSocketHandler: ChatWebSocketHandler,
    @Value("\${websocket.allowed-origins:*}")
    private val allowedOrigins: String
) : WebSocketConfigurer {

    override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
        registry.addHandler(chatWebSocketHandler, "/ws/chat")
            .setAllowedOrigins(allowedOrigins)
        // 移除SockJS，使用原生WebSocket
    }

    /**
     * Spring Security配置 - 禁用安全验证（暂时）
     * 注意：生产环境应该启用JWT验证
     */
    @Bean
    open fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .csrf { it.disable() }
            .authorizeRequests { authz ->
                authz
                    .antMatchers("/actuator/**").permitAll()
                    .antMatchers("/ws/**").permitAll() // WebSocket端点允许所有请求
                    .antMatchers("/chat/**").permitAll() // HTTP API端点也允许
                    .anyRequest().permitAll() // 暂时允许所有请求，生产环境应该改为authenticated
            }
            .httpBasic { it.disable() }

        return http.build()
    }
}