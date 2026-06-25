package com.tiktok.user.security

import com.tiktok.common.exception.AuthenticationException
import com.tiktok.common.util.JwtUtils
import com.tiktok.user.service.IUserService
import javax.servlet.FilterChain
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import java.io.PrintWriter
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

/**
 * JWT认证过滤器
 */
@Component
class JwtAuthenticationFilter(
    private val jwtUtils: JwtUtils,
    private val userService: IUserService
) : OncePerRequestFilter() {

    private val logger = LoggerFactory.getLogger(JwtAuthenticationFilter::class.java)

    // 不需要认证的路径（支持带context-path和不带的情况）
    private val excludePaths = setOf(
        "/api/v1/users/register",
        "/api/v1/users/login",
        "/api/v1/users/refresh",
        "/api/v1/users/username-register",
        "/api/v1/users/username-login",
        "/api/v1/users/phone-register",
        "/api/v1/users/email-login",
        "/api/v1/users/send-sms-code",
        "/api/v1/users/send-register-sms-code",
        "/api/v1/users/sms-login",
        "/api/v1/users/send-reset-password-code",
        "/api/v1/users/reset-password",
        "/api/v1/users/bind-email",
        "/api/v1/users/search",
        "/api/v1/users/",  // 公开用户信息获取接口
        "/api/v1/users/{userId}",  // 获取其他用户信息
        "/api/v1/users/{userId}/avatar",  // 获取用户头像
        "/api/v1/internal/",  // 内部API调用不需要认证
        "/api/v1/actuator/",
        "/api/v1/swagger-ui/",
        "/api/v1/v3/api-docs",
        // 公开的视频接口 - 无需登录即可访问
        "/api/v1/videos/users/",
        "/api/v1/videos/recommend",
        "/api/v1/videos/",
        "/api/v1/videos/{videoId}",  // 视频详情
        "/api/v1/videos/search",  // 视频搜索
        "/api/v1/videos/tags/",  // 标签视频
        "/api/v1/videos/works",  // 作品列表
        // 不带前缀的兼容（旧版）
        "/users/register",
        "/users/login",
        "/users/refresh",
        "/users/username-register",
        "/users/username-login",
        "/users/phone-register",
        "/users/email-login",
        "/users/send-sms-code",
        "/users/send-register-sms-code",
        "/users/sms-login",
        "/users/send-reset-password-code",
        "/users/reset-password",
        "/users/bind-email",
        "/users/search",
        "/users/",
        "/users/{userId}",
        "/users/{userId}/avatar",
        "/internal/",
        "/actuator/",
        "/swagger-ui/",
        "/v3/api-docs",
        "/videos/users/",
        "/videos/recommend",
        "/videos/",
        "/videos/{videoId}",
        "/videos/search",
        "/videos/tags/",
        "/videos/works"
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
                    requestURI == path || requestURI.endsWith(path) || requestURI.contains(path)
                }) {
                logger.info("Request $requestURI is in exclude paths")
                // 对于internal路径，完全跳过认证（服务间调用）
                if (requestURI.contains("/internal/")) {
                    logger.info("Internal API call $requestURI, skipping authentication completely")
                    filterChain.doFilter(request, response)
                    return
                }
                // 如果没有 Authorization 或格式不对，则直接跳过认证（保持原行为）
                if (authHeader.isNullOrBlank() || !authHeader.startsWith("Bearer ")) {
                    logger.info("No valid Authorization header for excluded path $requestURI, skipping authentication")
                    filterChain.doFilter(request, response)
                    return
                }
                // 否则继续进行认证流程（支持前端在搜索时携带 token，便于过滤已关注用户）
            }

            logger.info("Request $requestURI requires authentication (or optional auth header present)")

            // 使用在函数顶部读取的 authHeader 继续进行认证校验
            if (authHeader.isNullOrBlank() || !authHeader.startsWith("Bearer ")) {
                logger.warn("Missing or invalid Authorization header for path: $requestURI")
                throw AuthenticationException("缺少认证令牌")
            }

            // 提取Token
            val token = authHeader.substring(7)
            if (token.isBlank()) {
                logger.warn("Empty token for path: $requestURI")
                throw AuthenticationException("无效的认证令牌")
            }

            // 验证Token
            if (!jwtUtils.validateToken(token)) {
                logger.warn("Invalid token for path: $requestURI")
                throw AuthenticationException("无效的认证令牌")
            }

            // 检查Token是否过期
            if (jwtUtils.isTokenExpired(token)) {
                logger.warn("Expired token for path: $requestURI")
                throw AuthenticationException("认证令牌已过期")
            }

            // 获取用户ID并验证用户存在
            val userId = jwtUtils.getUserIdFromToken(token)
            if (!userService.validateToken(token)) {
                logger.warn("Token validation failed for userId: $userId, path: $requestURI")
                throw AuthenticationException("用户认证失败")
            }

            // 检查用户状态：是否被封禁
            val user = userService.findById(userId)
            if (user != null && user.isDisabled()) {
                logger.warn("User account is disabled: userId=$userId, path: $requestURI")
                response.status = HttpServletResponse.SC_FORBIDDEN
                response.contentType = "application/json;charset=UTF-8"
                response.characterEncoding = "UTF-8"
                val writer: PrintWriter = response.writer
                writer.write(
                    """
                    {"code":403,"message":"您的账户已被封禁，具体原因请联系客服","data":null,"timestamp":${System.currentTimeMillis()}}
                    """.trimIndent()
                )
                writer.flush()
                return
            }

            // 创建认证对象并设置到SecurityContext
            val username = jwtUtils.getUsernameFromToken(token)
            val authentication = JwtAuthenticationToken(userId, username, token, emptyList())
            authentication.details = WebAuthenticationDetailsSource().buildDetails(request)

            SecurityContextHolder.getContext().authentication = authentication

            // 将用户ID放入请求属性中，供后续使用
            request.setAttribute("userId", userId)
            request.setAttribute("username", username)

            logger.debug("Authentication successful for userId: $userId, path: $requestURI")
            // 生成新的访问令牌以延长会话（滑动过期）
            try {
                val refreshedToken = jwtUtils.generateToken(userId, username)
                response.setHeader("X-Access-Token", refreshedToken)
                logger.debug("Issued refreshed token for userId: $userId")
            } catch (e: Exception) {
                logger.warn("Failed to generate refreshed token for userId: $userId - ${e.message}")
            }

            // 认证成功，继续执行过滤链
            filterChain.doFilter(request, response)
        } catch (e: AuthenticationException) {
            logger.warn("Authentication failed for path: $requestURI, error: ${e.message}")
            response.status = HttpServletResponse.SC_UNAUTHORIZED
            response.contentType = "application/json;charset=UTF-8"
            val writer: PrintWriter = response.writer
            writer.write(
                """
                {"code":401,"message":"${e.message}","data":null,"timestamp":${System.currentTimeMillis()}}
                """.trimIndent()
            )
            writer.flush()
            return
        } catch (e: Exception) {
            logger.error("Unexpected authentication error for path: $requestURI", e)
            response.status = HttpServletResponse.SC_UNAUTHORIZED
            response.contentType = "application/json;charset=UTF-8"
            val writer: PrintWriter = response.writer
            writer.write(
                """
                {"code":401,"message":"认证过程发生错误","data":null,"timestamp":${System.currentTimeMillis()}}
                """.trimIndent()
            )
            writer.flush()
            return
        }
    }
}
