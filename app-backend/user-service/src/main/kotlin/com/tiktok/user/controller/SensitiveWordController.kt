package com.tiktok.user.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.user.service.ISensitiveWordService
import org.springframework.web.bind.annotation.*

/**
 * 敏感词相关接口（供APP调用）
 */
@RestController
@RequestMapping("/api/v1")
class SensitiveWordController(
    private val sensitiveWordService: ISensitiveWordService
) {

    /**
     * 获取所有敏感词列表
     */
    @GetMapping("/sensitive-words")
    fun getSensitiveWords(): ApiResponse<List<String>> {
        return try {
            val words = sensitiveWordService.getAllEnabledSensitiveWords()
                .map { it.word }
            ApiResponse.success(words)
        } catch (e: Exception) {
            ApiResponse.error(500, "获取敏感词失败")
        }
    }
}
