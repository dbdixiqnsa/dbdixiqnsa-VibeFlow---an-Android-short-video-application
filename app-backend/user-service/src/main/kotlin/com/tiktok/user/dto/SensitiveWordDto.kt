package com.tiktok.user.dto

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * 敏感词DTO
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class SensitiveWordDto(
    val id: Long,
    val word: String,
    val category: String? = null,
    val status: Int? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
) {
    /**
     * 是否启用（status == 1 表示启用）
     */
    val enabled: Boolean
        get() = status == 1
}
