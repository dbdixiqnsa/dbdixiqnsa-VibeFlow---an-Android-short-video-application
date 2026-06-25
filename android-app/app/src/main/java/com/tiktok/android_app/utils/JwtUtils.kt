package com.tiktok.android_app.utils

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.jsonwebtoken.security.Keys
import java.security.Key
import java.util.*
import javax.crypto.SecretKey
import org.json.JSONException
import org.json.JSONObject

object JwtUtils {

    // JWT密钥 - 与后端保持一致
    private const val SECRET_KEY = "your_jwt_secret_key_here"
    private const val EXPIRATION_TIME = 24 * 60 * 60 * 1000L // 24小时

    private val secretKey: SecretKey by lazy {
        val keyString = if (SECRET_KEY.length < 32) {
            SECRET_KEY.padEnd(32, '0')
        } else {
            SECRET_KEY
        }
        Keys.hmacShaKeyFor(keyString.toByteArray(Charsets.UTF_8))
    }

    /**
     * 生成JWT Token
     * @param userId 用户ID
     * @param username 用户名
     * @param roles 用户角色列表
     * @return JWT token字符串
     */
    fun generateToken(userId: Long, username: String, roles: List<String> = emptyList()): String {
        val now = Date()
        val expiryDate = Date(now.time + EXPIRATION_TIME)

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
     * 生成测试token（用于开发调试）
     * @param userId 用户ID
     * @param username 用户名
     * @return JWT token字符串
     */
    fun generateTestToken(userId: Long = 1, username: String = "test"): String {
        return generateToken(userId, username, listOf("USER"))
    }

    /**
     * 从JWT Token中提取用户ID
     * @param token JWT token字符串
     * @return 用户ID
     */
    fun getUserIdFromToken(token: String): Long {
        return try {
            val payload = decodeJwtPayload(token)
            val json = JSONObject(payload)
            json.optString("sub", "0").toLongOrNull() ?: 0L
        } catch (e: Exception) {
            android.util.Log.e("JwtUtils", "Failed to parse token", e)
            0L
        }
    }

    /**
     * 从Context中获取当前用户ID
     * @param context Android上下文
     * @return 用户ID，如果未登录返回0
     */
    fun getUserId(context: android.content.Context): Long {
        return try {
            val prefs = context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) {
                getUserIdFromToken(token)
            } else {
                0L
            }
        } catch (e: Exception) {
            android.util.Log.e("JwtUtils", "Failed to get user id", e)
            0L
        }
    }

    /**
     * 从JWT Token中提取用户名
     * @param token JWT token字符串
     * @return 用户名
     */
    fun getUsernameFromToken(token: String): String {
        return try {
            val payload = decodeJwtPayload(token)
            val json = JSONObject(payload)
            json.optString("username", "")
        } catch (e: Exception) {
            android.util.Log.e("JwtUtils", "Failed to parse token", e)
            ""
        }
    }

    /**
     * 验证JWT Token是否有效（基础验证）
     * @param token JWT token字符串
     * @return 是否有效
     */
    fun isTokenValid(token: String): Boolean {
        return try {
            // 基础格式验证
            val parts = token.split(".")
            if (parts.size != 3) return false

            // 尝试解析payload
            val payload = decodeJwtPayload(token)
            val json = JSONObject(payload)

            // 检查是否过期（如果有exp字段）
            val exp = json.optLong("exp", 0)
            if (exp > 0) {
                val now = System.currentTimeMillis() / 1000
                if (now > exp) return false
            }

            true
        } catch (e: Exception) {
            android.util.Log.e("JwtUtils", "Token validation failed", e)
            false
        }
    }

    /**
     * 解码JWT的payload部分（不验证签名）
     */
    private fun decodeJwtPayload(token: String): String {
        val parts = token.split(".")
        if (parts.size < 2) throw IllegalArgumentException("Invalid JWT token")

        // 解码Base64URL
        val payload = parts[1]
        return String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE))
    }
}