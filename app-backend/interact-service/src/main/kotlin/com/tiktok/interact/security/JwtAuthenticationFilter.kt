package com.tiktok.interact.security

import com.tiktok.interact.util.JwtUtils
import com.tiktok.common.exception.AuthenticationException
import org.slf4j.LoggerFactory
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import javax.servlet.FilterChain
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse

/**
 * JWT认证过滤器
 */
@Component
class JwtAuthenticationFilter : OncePerRequestFilter() {

    private val logger = LoggerFactory.getLogger(JwtAuthenticationFilter::class.java)

    // 不需要认证的路径
    private val excludePaths = setOf(
        "/actuator/",
        "/swagger-ui/",
        "/v3/api-docs",
        "/api/v1/users/internal/"  // 内部API路径，由自己处理token校验
    )

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val requestURI = request.requestURI
        val authHeader = request.getHeader("Authorization")

        logger.info("JwtAuthenticationFilter processing request: $requestURI, has auth header: ${authHeader != null}")

        try {
            // 检查是否是不需要认证的路径
            if (excludePaths.any { path ->
                    requestURI.startsWith(path)
                }) {
                logger.info("Request $requestURI is in exclude paths")
                filterChain.doFilter(request, response)
                return
            }

            // 检查Authorization头
            if (authHeader.isNullOrBlank() || !authHeader.startsWith("Bearer ")) {
                logger.warn("Missing or invalid Authorization header for path: $requestURI")
                response.status = HttpServletResponse.SC_UNAUTHORIZED
                response.contentType = "application/json;charset=UTF-8"
                response.writer.write(
                    """
                    {
                        "code": 401,
                        "message": "缺少有效的Authorization头",
                        "data": null,
                        "timestamp": ${System.currentTimeMillis()}
                    }
                    """.trimIndent()
                )
                return
            }

            val token = authHeader.substringAfter("Bearer ").trim()

            // 验证token
            if (!JwtUtils.validateToken(token)) {
                logger.warn("Invalid token for path: $requestURI")
                response.status = HttpServletResponse.SC_UNAUTHORIZED
                response.contentType = "application/json;charset=UTF-8"
                response.writer.write(
                    """
                    {
                        "code": 401,
                        "message": "无效的认证令牌",
                        "data": null,
                        "timestamp": ${System.currentTimeMillis()}
                    }
                    """.trimIndent()
                )
                return
            }

            // 从token中获取用户ID
            val userId = JwtUtils.getUserIdFromToken(token)
            logger.info("Authenticated user $userId for path: $requestURI")

            // 创建认证对象
            val authentication = UsernamePasswordAuthenticationToken(userId, null, emptyList())
            authentication.details = WebAuthenticationDetailsSource().buildDetails(request)

            // 设置到SecurityContext
            SecurityContextHolder.getContext().authentication = authentication

            filterChain.doFilter(request, response)
        } catch (e: Exception) {
            logger.error("Authentication failed for path: $requestURI, error: ${e.message}")
            response.status = HttpServletResponse.SC_UNAUTHORIZED
            response.contentType = "application/json;charset=UTF-8"
            response.writer.write(
                """
                {
                    "code": 401,
                    "message": "认证失败: ${e.message}",
                    "data": null,
                    "timestamp": ${System.currentTimeMillis()}
                }
                """.trimIndent()
            )
        }
    }
}