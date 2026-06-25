package com.tiktok.user.config

import com.tiktok.common.util.JwtUtils
import com.tiktok.user.security.JwtAuthenticationFilter
import com.tiktok.user.service.IUserService
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter

/**
 * Spring Security配置
 */
@Configuration
@EnableWebSecurity
open class SecurityConfig {

    /**
     * 密码编码器
     */
    @Bean
    open fun passwordEncoder(): PasswordEncoder {
        return BCryptPasswordEncoder()
    }

    /**
     * 安全过滤链配置
     */
    @Bean
    open fun filterChain(
        http: HttpSecurity,
        jwtUtils: JwtUtils,
        userService: IUserService
    ): SecurityFilterChain {
        // 创建JWT认证过滤器实例
        val jwtAuthenticationFilter = JwtAuthenticationFilter(jwtUtils, userService)

        http
            // 禁用CSRF，因为使用JWT
            .csrf { it.disable() }

            // 配置请求授权
            .authorizeHttpRequests { authz ->
                authz
                    // 公开接口 - 逐个配置避免类型推断问题
                    .antMatchers("/users/register").permitAll()
                    .antMatchers("/users/login").permitAll()
                    .antMatchers("/users/refresh").permitAll()
                    .antMatchers("/users/username-register").permitAll()
                    .antMatchers("/users/username-login").permitAll()
                    .antMatchers("/users/phone-register").permitAll()
                    .antMatchers("/users/email-login").permitAll()
                    .antMatchers("/users/send-sms-code").permitAll()
                    .antMatchers("/users/send-register-sms-code").permitAll()
                    .antMatchers("/users/sms-login").permitAll()
                    .antMatchers("/users/send-reset-password-code").permitAll()
                    .antMatchers("/users/reset-password").permitAll()
                    .antMatchers("/users/account-recovery/by-phone").permitAll()
                    .antMatchers("/users/account-recovery/by-email").permitAll()
                    .antMatchers("/users/check-phone").permitAll()
                    .antMatchers("/users/check-email").permitAll()
                    .antMatchers("/users/bind-email").permitAll()
                    .antMatchers("/users/search").permitAll()
                    .antMatchers("/users/").permitAll()
                    .antMatchers("/users/{userId}").permitAll()
                    .antMatchers("/users/{userId}/avatar").permitAll()
                    .antMatchers("/internal/**").permitAll()
                    .antMatchers("/actuator/**").permitAll()
                    .antMatchers("/swagger-ui/**").permitAll()
                    .antMatchers("/v3/api-docs/**").permitAll()
                    // 公开的视频接口 - 无需登录即可访问
                    .antMatchers("/videos/users/**").permitAll()
                    .antMatchers("/videos/recommend").permitAll()
                    .antMatchers("/videos/{videoId}").permitAll()
                    .antMatchers("/videos/search").permitAll()
                    .antMatchers("/videos/tags/**").permitAll()
                    .antMatchers("/videos/works").permitAll()
                    // 其他请求需要认证
                    .anyRequest().authenticated()
            }

            // 配置会话管理
            .sessionManagement { session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            }

            // 禁用表单登录和HTTP Basic认证
            .formLogin { it.disable() }
            .httpBasic { it.disable() }

            // 添加JWT认证过滤器
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter::class.java)

        return http.build()
    }
}
