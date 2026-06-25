package com.tiktok.android_app.utils

import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.widget.TextView
import androidx.core.content.ContextCompat
import io.noties.markwon.Markwon
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin

/**
 * Markdown 工具类
 * 用于在 Android TextView 中正确渲染 Markdown 格式的文本
 */
object MarkdownUtils {

    /**
     * 创建配置好的 Markwon 实例
     */
    fun createMarkwon(textView: TextView): Markwon {
        return Markwon.builder(textView.context)
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(TablePlugin.create(textView.context))
            .build()
    }

    /**
     * 渲染 Markdown 文本到 TextView
     */
    fun renderMarkdown(textView: TextView, markdownText: String) {
        val markwon = createMarkwon(textView)
        markwon.setMarkdown(textView, markdownText)
    }

    /**
     * 渲染 Markdown 文本并返回 Spanned（用于自定义显示）
     */
    fun toSpanned(textView: TextView, markdownText: String): Spanned {
        val markwon = createMarkwon(textView)
        return markwon.toMarkdown(markdownText)
    }

    /**
     * 简单的 Markdown 处理（不使用库）
     * 处理标题、强调等基本格式
     */
    fun parseSimpleMarkdown(text: String, textView: TextView): SpannableStringBuilder {
        val context = textView.context
        val colorPrimary = ContextCompat.getColor(context, android.R.color.black)
        val colorSecondary = ContextCompat.getColor(context, android.R.color.darker_gray)

        val builder = SpannableStringBuilder()
        val lines = text.split("\n")

        for ((index, line) in lines.withIndex()) {
            when {
                // H1: # 标题
                line.startsWith("# ") -> {
                    val titleText = line.substring(2)
                    val start = builder.length
                    builder.append(titleText)
                    builder.setSpan(
                        AbsoluteSizeSpan(24, true),
                        start,
                        builder.length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    builder.setSpan(
                        ForegroundColorSpan(colorPrimary),
                        start,
                        builder.length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                // H2: ## 标题
                line.startsWith("## ") -> {
                    val titleText = line.substring(3)
                    val start = builder.length
                    builder.append(titleText)
                    builder.setSpan(
                        AbsoluteSizeSpan(20, true),
                        start,
                        builder.length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    builder.setSpan(
                        ForegroundColorSpan(colorPrimary),
                        start,
                        builder.length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                // H3: ### 标题
                line.startsWith("### ") -> {
                    val titleText = line.substring(4)
                    val start = builder.length
                    builder.append(titleText)
                    builder.setSpan(
                        AbsoluteSizeSpan(18, true),
                        start,
                        builder.length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    builder.setSpan(
                        ForegroundColorSpan(colorPrimary),
                        start,
                        builder.length,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                // 普通文本
                else -> {
                    builder.append(processInlineFormatting(line))
                }
            }

            // 非最后一行添加换行
            if (index < lines.size - 1) {
                builder.append("\n")
            }
        }

        return builder
    }

    /**
     * 处理行内格式（粗体、斜体等）
     */
    private fun processInlineFormatting(text: String): String {
        // 移除 Markdown 标记但保留格式效果
        var processed = text
            .replace(Regex("""\*\*(.+?)\*\*"""), "$1")  // **粗体** -> 粗体
            .replace(Regex("""\*(.+?)\*"""), "$1")      // *斜体* -> 斜体
            .replace(Regex("""~~(.+?)~~"""), "$1")      // ~~删除线~~ -> 删除线
            .replace(Regex("""`(.+?)`"""), "$1")        // `代码` -> 代码

        return processed
    }
}