package com.tiktok.user.service

import com.tiktok.user.dto.SensitiveWordDto

/**
 * 敏感词服务接口
 */
interface ISensitiveWordService {

    /**
     * 获取所有已启用的敏感词（只返回status=1的）
     */
    fun getAllEnabledSensitiveWords(): List<SensitiveWordDto>

    /**
     * 检查文本是否包含敏感词
     */
    fun checkSensitiveWords(text: String): List<String>

    /**
     * 检查文本是否包含敏感词（返回第一个匹配的敏感词）
     */
    fun containsSensitiveWord(text: String): String?

    /**
     * 检查文本是否包含敏感词（返回所有匹配的敏感词）
     */
    fun containsAllSensitiveWords(text: String): List<String>
}
