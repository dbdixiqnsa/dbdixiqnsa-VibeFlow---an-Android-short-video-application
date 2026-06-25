package com.tiktok.android_app.utils

/**
 * 数字格式化工具：将大数字转换为带单位的字符串
 * 规则：
 * - 小于1万：直接显示数字（如4500）
 * - 1万到100万之间：显示X.X万（如3.4万、25.1万）
 * - 100万到1亿之间：显示100万+
 * - 1亿到100亿之间：显示X.X亿（如6.1亿）
 * - 超过100亿：显示100亿+
 */
object NumberFormatter {
    private const val WAN = 10000L           // 1万
    private const val MILLION = 1000000L      // 100万
    private const val HUNDRED_MILLION = 100000000L  // 1亿
    private const val TEN_BILLION = 10000000000L    // 100亿

    fun formatCount(value: Long): String {
        return when {
            value < WAN -> value.toString()  // 小于1万直接显示
            value < MILLION -> {  // 1万到100万之间，显示X.X万（截断）
                val wan = value.toDouble() / WAN
                val truncated = (wan * 10).toLong() / 10.0
                String.format("%.1f万", truncated).replace(".0万", "万")
            }
            value < HUNDRED_MILLION -> {  // 100万到1亿之间，显示100万+
                "100万+"
            }
            value < TEN_BILLION -> {  // 1亿到100亿之间，显示X.X亿（截断）
                val yi = value.toDouble() / HUNDRED_MILLION
                val truncated = (yi * 10).toLong() / 10.0
                String.format("%.1f亿", truncated).replace(".0亿", "亿")
            }
            else -> "100亿+"  // 超过100亿
        }
    }
}


