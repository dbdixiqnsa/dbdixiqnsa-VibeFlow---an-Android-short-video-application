package com.tiktok.user.service

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom

/**
 * 短信验证码服务类
 * 使用内存存储验证码，生产环境建议使用Redis
 */
@Service
class SmsVerificationService {

    private val logger = LoggerFactory.getLogger(SmsVerificationService::class.java)

    // 存储验证码的内存缓存 (生产环境应该使用Redis)
    private val verificationCodes = ConcurrentHashMap<String, VerificationCode>()

    // 验证码有效期（5分钟）
    private val CODE_EXPIRY_TIME = 5 * 60 * 1000L

    // 验证码长度
    private val CODE_LENGTH = 4

    /**
     * 发送短信验证码
     */
    fun sendVerificationCode(phone: String): String {
        logger.info("Sending verification code to phone: $phone")

        // 生成4位随机验证码
        val code = generateVerificationCode()

        // 生成验证码ID
        val codeId = UUID.randomUUID().toString()

        // 存储验证码信息
        val verificationCode = VerificationCode(
            code = code,
            phone = phone,
            codeId = codeId,
            createTime = System.currentTimeMillis(),
            isUsed = false
        )

        verificationCodes[codeId] = verificationCode

        // 模拟发送短信（实际项目中需要调用短信服务）
        logger.info("Verification code sent to $phone: $code (Code ID: $codeId)")

        // 清理过期验证码
        cleanupExpiredCodes()

        return codeId
    }

    /**
     * 验证短信验证码
     */
    fun verifyCode(codeId: String, inputCode: String): Boolean {
        val verificationCode = verificationCodes[codeId]

        if (verificationCode == null) {
            logger.warn("Verification code not found for codeId: $codeId")
            return false
        }

        // 检查是否已使用
        if (verificationCode.isUsed) {
            logger.warn("Verification code already used for codeId: $codeId")
            return false
        }

        // 检查是否过期
        if (System.currentTimeMillis() - verificationCode.createTime > CODE_EXPIRY_TIME) {
            logger.warn("Verification code expired for codeId: $codeId")
            verificationCodes.remove(codeId)
            return false
        }

        // 验证验证码
        val isValid = verificationCode.code == inputCode
        if (isValid) {
            // 标记为已使用
            verificationCode.isUsed = true
            verificationCodes[codeId] = verificationCode
            logger.info("Verification code validated successfully for codeId: $codeId")
        } else {
            logger.warn("Invalid verification code for codeId: $codeId")
        }

        return isValid
    }

    /**
     * 根据手机号获取最新的验证码ID（用于兼容旧的验证方式）
     */
    fun getLatestCodeIdByPhone(phone: String): String? {
        return verificationCodes.entries
            .filter { it.value.phone == phone && !it.value.isUsed }
            .maxByOrNull { it.value.createTime }
            ?.key
    }

    /**
     * 生成随机验证码
     */
    private fun generateVerificationCode(): String {
        val random = ThreadLocalRandom.current()
        val code = StringBuilder()

        repeat(CODE_LENGTH) {
            code.append(random.nextInt(10)) // 0-9的随机数字
        }

        return code.toString()
    }

    /**
     * 清理过期的验证码
     */
    private fun cleanupExpiredCodes() {
        val currentTime = System.currentTimeMillis()
        val expiredKeys = verificationCodes.entries
            .filter { currentTime - it.value.createTime > CODE_EXPIRY_TIME }
            .map { it.key }

        expiredKeys.forEach { verificationCodes.remove(it) }

        if (expiredKeys.isNotEmpty()) {
            logger.info("Cleaned up ${expiredKeys.size} expired verification codes")
        }
    }

    /**
     * 验证码数据类
     */
    data class VerificationCode(
        val code: String,
        val phone: String,
        val codeId: String,
        val createTime: Long,
        var isUsed: Boolean
    )
}
