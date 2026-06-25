package com.tiktok.common.util

import com.tiktok.common.exception.TokenExpiredException
import com.tiktok.common.exception.TokenInvalidException
import io.jsonwebtoken.*
import io.jsonwebtoken.security.Keys
import javax.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.util.*
import javax.crypto.SecretKey

/**
 * JWT工具类
 */
@Component
class JwtUtils {

    private val logger = LoggerFactory.getLogger(JwtUtils::class.java)

    @Value("\${jwt.secret:defaultSecretKeyForJwtToken12345678901234567890}")
    private lateinit var secret: String

    @Value("\${jwt.expiration:86400}") // 默认24小时
    private var expiration: Long = 86400

    @Value("\${jwt.refresh-expiration:604800}") // 默认7天
    private var refreshExpiration: Long = 604800

    private lateinit var secretKey: SecretKey

    @PostConstruct
    fun init() {
        // 确保密钥长度足够
        val keyString = if (secret.length < 32) {
            secret.padEnd(32, '0')
        } else {
            secret
        }
        secretKey = Keys.hmacShaKeyFor(keyString.toByteArray(Charsets.UTF_8))
    }

    /**
     * 生成访问令牌
     */
    fun generateToken(userId: Long, username: String, roles: List<String> = emptyList()): String {
        val now = Date()
        val expiryDate = Date(now.time + expiration * 1000)

        return Jwts.builder()
            .setSubject(userId.toString())
            .claim("username", username)
            .claim("roles", roles)
            .claim("type", "access")
            .setIssuedAt(now)
            .setExpiration(expiryDate)
            .signWith(secretKey, SignatureAlgorithm.HS256)
            .compact()
    }

    /**
     * 生成刷新令牌
     */
    fun generateRefreshToken(userId: Long, username: String): String {
        val now = Date()
        val expiryDate = Date(now.time + refreshExpiration * 1000)

        return Jwts.builder()
            .setSubject(userId.toString())
            .claim("username", username)
            .claim("type", "refresh")
            .setIssuedAt(now)
            .setExpiration(expiryDate)
            .signWith(secretKey, SignatureAlgorithm.HS256)
            .compact()
    }

    /**
     * 解析令牌获取用户ID
     */
    fun getUserIdFromToken(token: String): Long {
        val claims = getClaimsFromToken(token)
        return claims.subject.toLong()
    }

    /**
     * 解析令牌获取用户名
     */
    fun getUsernameFromToken(token: String): String {
        val claims = getClaimsFromToken(token)
        return claims["username"] as String
    }

    /**
     * 解析令牌获取角色列表
     */
    @Suppress("UNCHECKED_CAST")
    fun getRolesFromToken(token: String): List<String> {
        val claims = getClaimsFromToken(token)
        return claims["roles"] as? List<String> ?: emptyList()
    }

    /**
     * 获取令牌类型
     */
    fun getTokenType(token: String): String {
        val claims = getClaimsFromToken(token)
        return claims["type"] as? String ?: "access"
    }

    /**
     * 验证令牌是否有效
     */
    fun validateToken(token: String): Boolean {
        try {
            getClaimsFromToken(token)
            return true
        } catch (e: Exception) {
            logger.warn("Token validation failed: ${e::class.simpleName} - ${e.message}")
            logger.debug("Token validation failed details", e)
            return false
        }
    }

    /**
     * 检查令牌是否过期
     */
    fun isTokenExpired(token: String): Boolean {
        try {
            val claims = getClaimsFromToken(token)
            return claims.expiration.before(Date())
        } catch (e: ExpiredJwtException) {
            return true
        }
    }

    /**
     * 刷新访问令牌
     */
    fun refreshToken(refreshToken: String): String? {
        try {
            if (!validateToken(refreshToken) || getTokenType(refreshToken) != "refresh") {
                return null
            }

            val userId = getUserIdFromToken(refreshToken)
            val username = getUsernameFromToken(refreshToken)

            return generateToken(userId, username)
        } catch (e: Exception) {
            logger.error("Failed to refresh token: ${e.message}", e)
            return null
        }
    }

    /**
     * 从令牌中获取声明
     */
    private fun getClaimsFromToken(token: String): Claims {
        try {
            return Jwts.parserBuilder()
                .setSigningKey(secretKey)
                .build()
                .parseClaimsJws(token)
                .body
        } catch (e: ExpiredJwtException) {
            throw TokenExpiredException("Token已过期")
        } catch (e: UnsupportedJwtException) {
            throw TokenInvalidException("不支持的Token格式")
        } catch (e: MalformedJwtException) {
            throw TokenInvalidException("Token格式错误")
        } catch (e: SignatureException) {
            throw TokenInvalidException("Token签名验证失败")
        } catch (e: IllegalArgumentException) {
            throw TokenInvalidException("Token参数异常")
        }
    }

    /**
     * 获取令牌剩余过期时间（秒）
     */
    fun getRemainingTime(token: String): Long {
        try {
            val claims = getClaimsFromToken(token)
            val now = Date().time
            val expiration = claims.expiration.time
            return (expiration - now) / 1000
        } catch (e: Exception) {
            return 0
        }
    }
}
