package com.tiktok.android_app.utils

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.tiktok.android_app.R

/**
 * 内容段落：纯文本 或 表格(表头+数据行)
 */
sealed class MarkdownSegment {
    data class Text(val content: String) : MarkdownSegment()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownSegment()
}

/**
 * Markdown 表格解析和渲染工具类
 * 支持将内容拆成「文本 + 表格」段落，表格用 TableLayout 单独渲染以正确换行和样式。
 */
object MarkdownTableParser {

    /**
     * 将 Markdown 内容按「文本 / 表格」拆成有序段落，表格不再出现在文本中。
     * @param content 完整 Markdown（可能含多个表格）
     * @return 段落列表，文本用 [MarkdownSegment.Text]，表格用 [MarkdownSegment.Table]
     */
    fun parseToSegments(content: String): List<MarkdownSegment> {
        if (content.isBlank()) return listOf(MarkdownSegment.Text(content))
        val segments = mutableListOf<MarkdownSegment>()
        val lines = content.split("\n")
        var i = 0
        val currentText = StringBuilder()

        while (i < lines.size) {
            val line = lines[i]
            val tableBlock = tryParseTableFrom(lines, i)
            if (tableBlock != null) {
                val (headers, rows, consumed) = tableBlock
                if (currentText.isNotBlank()) {
                    segments.add(MarkdownSegment.Text(currentText.toString().trim()))
                    currentText.clear()
                }
                segments.add(MarkdownSegment.Table(headers, rows))
                i += consumed
                continue
            }
            if (currentText.isNotEmpty()) currentText.append("\n")
            currentText.append(line)
            i++
        }
        if (currentText.isNotBlank()) {
            segments.add(MarkdownSegment.Text(currentText.toString().trim()))
        }
        return if (segments.isEmpty()) listOf(MarkdownSegment.Text(content)) else segments
    }

    /**
     * 从 lines[start] 起尝试解析一个完整 Markdown 表格。
     * 返回 (headers, rows, 消耗行数) 或 null。
     */
    private fun tryParseTableFrom(lines: List<String>, start: Int): Triple<List<String>, List<List<String>>, Int>? {
        if (start + 2 > lines.size) return null
        val headerLine = lines[start].trim()
        val separatorLine = lines[start + 1].trim()
        if (!headerLine.startsWith("|") || !headerLine.endsWith("|")) return null
        if (!separatorLine.contains("-") && !separatorLine.contains(":")) return null
        val headers = parseRow(headerLine)
        if (headers.isEmpty()) return null
        val rows = mutableListOf<List<String>>()
        var j = start + 2
        while (j < lines.size) {
            val rowLine = lines[j].trim()
            if (!rowLine.startsWith("|") || !rowLine.endsWith("|")) break
            rows.add(parseRow(rowLine))
            j++
        }
        return Triple(headers, rows, j - start)
    }

    private fun parseRow(line: String): List<String> {
        return line.removePrefix("|").removeSuffix("|")
            .split("|")
            .map { it.trim() }
    }

    /**
     * 从 Markdown 文本中提取表格并渲染为 TableLayout（仅第一个表格）
     * @param context Android 上下文
     * @param content 包含 Markdown 表格的文本
     * @return Pair<纯文本(不含表格), TableLayout(如果存在表格)>
     */
    fun parseAndRender(context: Context, content: String): Pair<String, TableLayout?> {
        val segments = parseToSegments(content)
        val firstTable = segments.filterIsInstance<MarkdownSegment.Table>().firstOrNull()
        val textWithoutTables = segments
            .filterIsInstance<MarkdownSegment.Text>()
            .joinToString("\n\n") { it.content }
            .trim()
        val tableLayout = firstTable?.let { createStyledTable(context, it.headers, it.rows) }
        return Pair(textWithoutTables, tableLayout)
    }

    /**
     * 创建带样式的 TableLayout，供外部在列表中插入使用。
     */
    fun createStyledTable(
        context: Context,
        headers: List<String>,
        rows: List<List<String>>
    ): TableLayout {
        return createStyledTableInternal(context, headers, rows)
    }

    /**
     * 创建带有自定义样式的表格（内部实现）
     * 包含水平滚动支持
     */
    private fun createStyledTableInternal(
        context: Context,
        headers: List<String>,
        rows: List<List<String>>
    ): TableLayout {
        // 创建 TableLayout，设置不自动收缩列宽
        val tableLayout = TableLayout(context).apply {
            layoutParams = TableLayout.LayoutParams(
                TableLayout.LayoutParams.WRAP_CONTENT,  // 使用 WRAP_CONTENT 而不是 MATCH_PARENT
                TableLayout.LayoutParams.WRAP_CONTENT
            )
            // 移除自动拉伸和收缩，让列宽根据内容决定
            setStretchAllColumns(false)
            isShrinkAllColumns = false
            setPadding(0, 16, 0, 16)
        }

        val headerRow = TableRow(context).apply {
            layoutParams = TableRow.LayoutParams(
                TableRow.LayoutParams.MATCH_PARENT,
                TableRow.LayoutParams.WRAP_CONTENT
            )
        }

        val headerBackgroundColor = ContextCompat.getColor(context, R.color.tiktok_pink)
        val headerTextColor = Color.WHITE

        headers.forEach { header ->
            val cell = createTableCell(context, header, isHeader = true).apply {
                setBackgroundColor(headerBackgroundColor)
                setTextColor(headerTextColor)
                typeface = Typeface.DEFAULT_BOLD
            }
            headerRow.addView(cell, tableCellLayoutParams(context, headers.size))
        }
        tableLayout.addView(headerRow)

        val rowBackgroundColor1 = Color.WHITE
        val rowBackgroundColor2 = Color.parseColor("#F5F5F5")
        val cellTextColor = Color.BLACK

        rows.forEachIndexed { index, row ->
            val dataRow = TableRow(context).apply {
                layoutParams = TableRow.LayoutParams(
                    TableRow.LayoutParams.MATCH_PARENT,
                    TableRow.LayoutParams.WRAP_CONTENT
                )
            }
            val bgColor = if (index % 2 == 0) rowBackgroundColor1 else rowBackgroundColor2
            val maxCols = maxOf(headers.size, row.size)
            for (i in 0 until maxCols) {
                val cellText = row.getOrNull(i) ?: ""
                val cell = createTableCell(context, cellText, isHeader = false).apply {
                    setBackgroundColor(bgColor)
                    setTextColor(cellTextColor)
                }
                dataRow.addView(cell, tableCellLayoutParams(context, maxCols))
            }
            tableLayout.addView(dataRow)
        }

        return tableLayout
    }

    private fun tableCellLayoutParams(context: Context, columnCount: Int): TableRow.LayoutParams {
        return TableRow.LayoutParams(
            TableRow.LayoutParams.WRAP_CONTENT,  // 使用 WRAP_CONTENT 而非固定权重
            TableRow.LayoutParams.WRAP_CONTENT
        ).apply {
            marginStart = 1
            marginEnd = 1
            topMargin = 1
            bottomMargin = 1
        }
    }

    /**
     * 创建表格单元格，支持多行换行
     */
    private fun createTableCell(
        context: Context,
        text: String,
        isHeader: Boolean
    ): TextView {
        return TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isHeader) 13f else 12f)
            setPadding(24, 16, 24, 16)
            gravity = Gravity.CENTER  // 内容居中显示
            isSingleLine = false
            maxLines = 20
            setBackgroundResource(R.drawable.bg_table_cell)
        }
    }
}
