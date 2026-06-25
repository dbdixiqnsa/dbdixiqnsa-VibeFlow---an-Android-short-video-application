package com.tiktok.interact.util

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.SignatureAlgorithm
import io.jsonwebtoken.security.Keys
import java.security.Key
import java.util.*

/**
 * JWT工具类
 */
class JwtUtils {

    companion object {
        // JWT密钥 - 与其他服务保持一致
        private const val SECRET_KEY = "your_jwt_secret_key_here"
        private const val EXPIRATION_TIME = 24 * 60 * 60 * 1000L // 24小时

        private val key: Key by lazy {
            Keys.hmacShaKeyFor(SECRET_KEY.toByteArray(Charsets.UTF_8))
        }

        /**
         * 验证JWT token
         */
        fun validateToken(token: String): Boolean {
            return try {
                val claims = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(token)

                !claims.body.expiration.before(Date())
            } catch (e: Exception) {
                false
            }
        }

        /**
         * 从token中获取用户ID
         */
        fun getUserIdFromToken(token: String): Long {
            return try {
                val claims = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(token)

                claims.body.subject.toLong()
            } catch (e: Exception) {
                throw RuntimeException("Invalid JWT token")
            }
        }

        /**
         * 获取token剩余时间（毫秒）
         */
        fun getRemainingTime(token: String): Long {
            return try {
                val claims = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(token)

                claims.body.expiration.time - System.currentTimeMillis()
            } catch (e: Exception) {
                0L
            }
        }
    }
}