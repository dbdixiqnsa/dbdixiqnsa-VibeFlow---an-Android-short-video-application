package com.tiktok.android_app.utils

import com.tiktok.android_app.model.ProductCard
import com.tiktok.android_app.model.StoreCard

/**
 * AI Markdown 表格解析器
 * 将 AI 返回的 Markdown 表格内容解析为 ProductCard / StoreCard 列表
 */
object AiMarkdownTableParser {

    /**
     * 解析 AI 返回的内容，提取商品卡片和商家卡片
     * @param content AI 返回的完整内容（包含 Markdown 表格）
     * @return Pair(商品列表, 商家列表)
     */
    fun parseContent(content: String): Pair<List<ProductCard>, List<StoreCard>> {
        val products = mutableListOf<ProductCard>()
        val stores = mutableListOf<StoreCard>()

        // 检测并解析商品表格
        val productTableResult = parseProductTable(content)
        products.addAll(productTableResult)

        // 检测并解析商家表格（如果有）
        val storeTableResult = parseStoreTable(content)
        stores.addAll(storeTableResult)

        return Pair(products, stores)
    }

    /**
     * 解析商品表格
     * 表格格式示例：
     * | 商品名称 | 价格 | 销量 | 评分 | 店铺 | 操作 |
     * |---------|------|------|------|------|------|
     * | CPU | ¥320.00 | 0件 | ⭐0.0 | 电脑配件专营店 | 🛒 |
     */
    private fun parseProductTable(content: String): List<ProductCard> {
        val products = mutableListOf<ProductCard>()

        // 简化匹配：找到包含"商品名称"的所有行，然后向前找到表头
        val lines = content.split("\n")
        var inTable = false
        var headerLineIndex = -1

        for ((index, line) in lines.withIndex()) {
            // 检测表头行
            if (line.contains("|") && line.contains("商品名称") && !line.startsWith("|---")) {
                inTable = true
                headerLineIndex = index
                break
            }
        }

        if (headerLineIndex == -1) return products

        // 从表头开始收集所有表格行
        val tableLines = mutableListOf<String>()
        for (i in headerLineIndex until lines.size) {
            val line = lines[i]
            if (!line.contains("|") || line.startsWith("|---") || line.startsWith("|==")) {
                // 遇到非表格行且不是空行，停止收集
                if (line.isNotBlank() && !line.startsWith("|")) {
                    break
                }
            }
            if (line.contains("|")) {
                tableLines.add(line)
            }
        }

        if (tableLines.size < 2) return products

        // 解析表头获取列索引
        val headerLine = tableLines.first()
        val headers = parseMarkdownRow(headerLine)

        val nameIdx = headers.indexOfFirst { it.contains("商品名称") || it.contains("名称") }
        val priceIdx = headers.indexOfFirst { it.contains("价格") || it.contains("¥") }
        val salesIdx = headers.indexOfFirst { it.contains("销量") || it.contains("销售") }
        val ratingIdx = headers.indexOfFirst { it.contains("评分") || it.contains("星") }
        val storeIdx = headers.indexOfFirst { it.contains("店铺") || it.contains("商家") || it.contains("店") }

        if (nameIdx == -1) return products

        // 解析数据行
        for (i in 1 until tableLines.size) {
            val row = tableLines[i]
            val cells = parseMarkdownRow(row)

            if (cells.size <= nameIdx) continue

            val name = cells.getOrNull(nameIdx)?.trim() ?: continue
            if (name.isBlank() || name.contains("商品名称")) continue

            val price = cells.getOrNull(priceIdx)?.trim()?.let { cleanPrice(it) } ?: "¥0.00"
            val sales = cells.getOrNull(salesIdx)?.trim()?.let { cleanSales(it) } ?: "0"
            val rating = cells.getOrNull(ratingIdx)?.trim()?.let { cleanRating(it) } ?: "0.0"
            val storeName = cells.getOrNull(storeIdx)?.trim() ?: "店铺"

            // 由于没有 ID，先使用占位符
            products.add(
                ProductCard(
                    id = 0, // 客户端解析无法获取真实 ID，后续后端提供结构化数据后可补全
                    title = name,
                    price = price,
                    sales = sales,
                    rating = rating,
                    storeName = storeName,
                    storeId = 0 // 客户端解析无法获取真实 ID
                )
            )
        }

        return products
    }

    /**
     * 解析商家表格
     * 表格格式示例：
     * | 商家名称 | 描述 | 操作 |
     * |---------|------|------|
     * | 电脑配件专营店 | 专注电脑配件 | 🛒 |
     */
    private fun parseStoreTable(content: String): List<StoreCard> {
        val stores = mutableListOf<StoreCard>()

        // 匹配商家表格（包含"商家"或"店铺"关键词，但不是商品表格）
        val tablePattern = Regex(
            """\|\s*(商家名称|店铺名称|商家|店铺)\s*\|.*?\|[\s\S]*?(?=\n\n|\n[A-Z]|$)""",
            RegexOption.MULTILINE
        )

        val tableMatches = tablePattern.findAll(content)
        for (tableMatch in tableMatches) {
            val tableContent = tableMatch.value
            val lines = tableContent.split("\n").filter { it.contains("|") && !it.startsWith("|---") }

            if (lines.size < 2) continue

            // 解析表头
            val headerLine = lines.first()
            val headers = parseMarkdownRow(headerLine)

            val nameIdx = headers.indexOfFirst { it.contains("商家名称") || it.contains("店铺名称") || it.contains("商家") || it.contains("店铺") }
            val descIdx = headers.indexOfFirst { it.contains("描述") || it.contains("简介") || it.contains("说明") }

            if (nameIdx == -1) continue

            // 解析数据行
            for (i in 1 until lines.size) {
                val row = lines[i]
                val cells = parseMarkdownRow(row)

                if (cells.size <= nameIdx) continue

                val name = cells.getOrNull(nameIdx)?.trim() ?: continue
                if (name.isBlank() || name.contains("商家名称") || name.contains("店铺名称")) continue

                val description = cells.getOrNull(descIdx)?.trim() ?: ""

                stores.add(
                    StoreCard(
                        id = 0, // 客户端解析无法获取真实 ID
                        name = name,
                        description = description
                    )
                )
            }
        }

        return stores
    }

    /**
     * 解析单行 Markdown 表格
     */
    private fun parseMarkdownRow(row: String): List<String> {
        return row.trim()
            .removePrefix("|")
            .removeSuffix("|")
            .split("|")
            .map { it.trim() }
    }

    /**
     * 清理价格字符串
     */
    private fun cleanPrice(price: String): String {
        var cleaned = price.replace("¥", "")
            .replace("￥", "")
            .replace("元", "")
            .trim()
        if (cleaned.isNotBlank() && !cleaned.startsWith("¥")) {
            cleaned = "¥$cleaned"
        } else if (cleaned.isBlank()) {
            cleaned = "¥0.00"
        }
        return cleaned
    }

    /**
     * 清理销量字符串
     */
    private fun cleanSales(sales: String): String {
        return sales.replace("件", "")
            .replace("笔", "")
            .replace("+", "")
            .trim()
    }

    /**
     * 清理评分字符串
     */
    private fun cleanRating(rating: String): String {
        var cleaned = rating.replace("⭐", "")
            .replace("⭐", "")
            .replace("星", "")
            .trim()
        if (cleaned.isBlank()) {
            cleaned = "0.0"
        }
        return cleaned
    }

    /**
     * 清理内容，移除已解析的卡片部分
     * 用于在显示时隐藏已被解析为卡片的表格内容
     */
    fun cleanContent(content: String): String {
        var cleaned = content

        // 方案1：移除从"商品名称"表头开始到表格结束的内容
        val lines = cleaned.split("\n")
        val resultLines = mutableListOf<String>()
        var skipTable = false

        for (line in lines) {
            // 检测表格开始
            if (line.contains("|") && line.contains("商品名称") && !line.startsWith("|---")) {
                skipTable = true
                continue
            }

            // 如果在跳过表格模式中，检测表格结束（空行或非表格行）
            if (skipTable) {
                if (line.isBlank() || (!line.contains("|") && !line.startsWith("|"))) {
                    skipTable = false
                    resultLines.add(line)
                }
                continue
            }

            resultLines.add(line)
        }

        cleaned = resultLines.joinToString("\n")

        // 清理多余的空行
        cleaned = cleaned.replace(Regex("""[\n\r]{3,}"""), "\n\n")

        return cleaned.trim()
    }
}
