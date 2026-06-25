package com.tiktok.android_app.utils

import java.time.Duration
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * 时间格式化工具
 * 规则：
 * - 1分钟以内：刚刚
 * - 超过1分钟但在1小时以内：X分钟前
 * - 超过1小时但在24小时以内：X小时前
 * - 超过24小时但在7天以内：X天前
 * - 超过7天：显示月日（MM/dd）
 */
object TimeFormatter {

    /**
     * 格式化时间显示
     * @param timeStr ISO格式的时间字符串，如 "2026-01-13T20:02:01"
     * @return 格式化后的时间字符串
     */
    fun formatTime(timeStr: String): String {
        if (timeStr.isBlank()) return "刚刚"

        val dateTime = parseToLocalDateTime(timeStr) ?: return "刚刚"
        val now = LocalDateTime.now()
        val duration = Duration.between(dateTime, now)

        val hours = duration.toHours()

        return when {
            hours < 60 -> "刚刚"
            hours < 24 -> "${duration.toMinutes()}分钟前"
            hours < 24 * 7 -> "${hours}小时前"
            hours < 24 * 30 -> "${hours / 24}天前"
            hours < 24 * 30 * 3 -> "${hours / 24 / 7}周前"
            else -> dateTime.format(DateTimeFormatter.ofPattern("MM/dd"))
        }
    }

    /**
     * 解析时间字符串为 LocalDateTime
     * 支持多种格式：ISO 8601, 带毫秒, 带时区, MySQL DATETIME 格式等
     */
    private fun parseToLocalDateTime(input: String): LocalDateTime? {
        if (input.isBlank()) return null
        val trimmed = input.trim()

        // Try ISO instant with zone (e.g., 2026-01-13T20:02:01Z or 2026-01-13T20:02:01+08:00)
        try {
            val odt = OffsetDateTime.parse(trimmed)
            return odt.toLocalDateTime()
        } catch (_: Exception) {}

        // Try several common patterns (from most specific to least specific)
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss.SSS",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (p in patterns) {
            try {
                val fmt = DateTimeFormatter.ofPattern(p)
                return LocalDateTime.parse(trimmed, fmt)
            } catch (_: Exception) {}
        }

        // As a last resort, try replacing space with 'T' and parse with explicit formatter
        try {
            val isoForm = trimmed.replace(' ', 'T')
            return LocalDateTime.parse(isoForm, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        } catch (_: Exception) {}

        return null
    }
}
