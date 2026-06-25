package com.tiktok.user.service.impl

import com.tiktok.user.dto.SensitiveWordDto
import com.tiktok.user.entity.SensitiveWord
import com.tiktok.user.repository.SensitiveWordRepository
import com.tiktok.user.service.ISensitiveWordService
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * 敏感词服务实现类
 */
@Service
open class SensitiveWordServiceImpl(
    private val sensitiveWordRepository: SensitiveWordRepository
) : ISensitiveWordService {

    private val logger = LoggerFactory.getLogger(SensitiveWordServiceImpl::class.java)

    /**
     * 获取所有已启用的敏感词
     */
    override fun getAllEnabledSensitiveWords(): List<SensitiveWordDto> {
        return try {
            val sensitiveWords = sensitiveWordRepository.findByStatus(SensitiveWord.STATUS_ENABLED)
            logger.info("从本地数据库获取敏感词，数量: {}", sensitiveWords.size)
            sensitiveWords.map { word ->
                SensitiveWordDto(
                    id = word.id,
                    word = word.word,
                    category = word.category,
                    status = word.status
                )
            }
        } catch (e: Exception) {
            logger.error("从本地数据库获取敏感词失败: {}", e.message, e)
            emptyList()
        }
    }

    /**
     * 检查文本是否包含敏感词
     */
    override fun checkSensitiveWords(text: String): List<String> {
        if (text.isBlank()) {
            return emptyList()
        }

        val sensitiveWords = getAllEnabledSensitiveWords()
        logger.debug("检查敏感词，文本: {}, 敏感词数量: {}", text, sensitiveWords.size)
        if (sensitiveWords.isEmpty()) {
            return emptyList()
        }

        return sensitiveWords
            .filter { text.contains(it.word) }
            .map { it.word }
    }

    /**
     * 检查文本是否包含敏感词（返回第一个匹配的敏感词）
     */
    override fun containsSensitiveWord(text: String): String? {
        if (text.isBlank()) {
            return null
        }

        val sensitiveWords = getAllEnabledSensitiveWords()
        logger.debug("检查敏感词，文本: {}, 敏感词数量: {}", text, sensitiveWords.size)
        if (sensitiveWords.isEmpty()) {
            return null
        }

        return sensitiveWords
            .firstOrNull { text.contains(it.word) }
            ?.word
    }

    /**
     * 检查文本是否包含敏感词（返回所有匹配的敏感词）
     */
    override fun containsAllSensitiveWords(text: String): List<String> {
        if (text.isBlank()) {
            return emptyList()
        }

        val sensitiveWords = getAllEnabledSensitiveWords()
        logger.debug("检查所有敏感词，文本: {}, 敏感词数量: {}", text, sensitiveWords.size)
        if (sensitiveWords.isEmpty()) {
            return emptyList()
        }

        return sensitiveWords
            .filter { text.contains(it.word) }
            .map { it.word }
    }
}
