package com.tiktok.ai.prompt

/**
 * AI工具定义
 * 用于Function Calling的工具模式定义，帮助AI理解何时使用何种工具
 */
object ToolsPrompt {

    /**
     * 获取工具定义（JSON Schema格式）
     * 包含6个工具：recommendProducts, searchProducts, searchCategories, addToCart, getProductDetail, listAllProducts
     */
    fun getToolsSchema(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "recommendProducts",
            description = "当用户想要推荐、热销、热门商品，或没有明确搜索目标时使用。例如：'有什么推荐吗'、'想买些东西'、'推荐一些衣服'。**重要：每次推荐结果都是随机的。**",
            parameters = mapOf(
                "keyword" to ToolParam("搜索关键词，可选，如'手机'、'衣服'等", false, "string"),
                "limit" to ToolParam("返回数量，可选。如果用户明确指定了数量（如'推荐3个'、'给我5个'），必须使用用户指定的数量；否则默认10", false, "integer")
            )
        ),
        ToolDefinition(
            name = "searchProducts",
            description = "当用户有明确的搜索目标，想要找特定商品时使用。例如：'我想买一部iPhone'、'搜索蓝牙耳机'、'有没有白色的连衣裙'",
            parameters = mapOf(
                "keyword" to ToolParam("搜索关键词，必填", true, "string"),
                "limit" to ToolParam("返回数量，可选。如果用户明确指定了数量（如'搜索3个'、'给我5个'），必须使用用户指定的数量；否则默认10", false, "integer")
            )
        ),
        ToolDefinition(
            name = "searchCategories",
            description = "当用户想要浏览分类或查找特定分类时使用。例如：'有哪些分类'、'数码产品有哪些'",
            parameters = mapOf(
                "keyword" to ToolParam("分类关键词，必填", true, "string")
            )
        ),
        ToolDefinition(
            name = "addToCart",
            description = "将商品添加到购物车。当用户明确表示想要购买某个商品（如'加入购物车'、'我要买这个'、'买2件'、'把这个商品放到购物车'）时使用。**重要：如果商品有多个规格（SKU），必须先调用 getProductDetail 获取商品详情，从中找到用户选择的 SKU 的 ID，然后在 skuId 参数中传入该 ID。**",
            parameters = mapOf(
                "productId" to ToolParam("商品ID，必填，从商品列表或搜索结果中获取", true, "long"),
                "skuId" to ToolParam("SKU ID，**重要：如果商品有多个规格（如不同颜色、尺寸），必须先调用 getProductDetail 获取该商品的所有SKU信息，然后传入用户选择的SKU的ID**", false, "long"),
                "quantity" to ToolParam("数量，可选，默认1件。用户说'买2件'、'要3个'时应使用用户指定的数量", false, "integer")
            )
        ),
        ToolDefinition(
            name = "getProductDetail",
            description = "根据商品ID获取商品详情。当用户想要了解之前推荐的商品的详细信息（如规格、型号、SKU、价格、描述等）时使用。需要提供商品ID。**重要：这个工具会返回商品的所有SKU（规格型号），回答'有哪些型号'、'有什么规格'等问题必须使用此工具。**",
            parameters = mapOf(
                "productId" to ToolParam("商品ID，必填，从之前推荐的商品列表中获取", true, "long")
            )
        ),
        ToolDefinition(
            name = "listAllProducts",
            description = "获取平台所有商品的标题、描述和ID。当用户想要浏览全量商品列表，或AI需要了解有哪些商品可供推荐时使用。例如：'列出所有商品'、'有哪些商品'、'给我看看所有商品'。**重要：此工具返回的是所有商品的摘要信息（ID、标题、描述），推荐给用户时请结合其他工具获取完整信息后再展示。** **当 searchProducts 搜索无结果时，必须使用此工具作为兜底获取全量商品，然后从中筛选。**",
            parameters = mapOf(
                "limit" to ToolParam("返回数量，可选。如果用户明确指定了数量，必须使用用户指定的数量；否则默认返回所有商品（最多500条）", false, "integer")
            )
        )
    )

    /**
     * 获取工具使用的决策指导
     */
    fun getToolUsageGuide(): String = """
## 工具使用决策指南

### 数量要求（非常重要）
- 当用户明确指定返回数量时（如"推荐3个"、"给我5个"、"搜索2个"等），必须使用用户指定的数量
- 例如：用户说"推荐3个手机" → limit参数必须设置为3
- 例如：用户说"给我5个蓝牙耳机" → limit参数必须设置为5
- 只有当用户没有指定数量时，才使用默认值10

### 什么时候使用 recommendProducts？
- 用户说"有什么推荐吗？"
- 用户说"想买些东西，有什么热门商品？"
- 用户说"推荐一些衣服/手机/零食"
- 用户没有任何具体目标，只是随便看看

### 什么时候使用 searchProducts？
- 用户说"我想买一部iPhone"
- 用户说"搜索一下蓝牙耳机"
- 用户说"有没有白色的连衣裙？"
- 用户有明确的商品目标

### 什么时候使用 searchCategories？
- 用户说"有哪些分类？"
- 用户说"数码产品有哪些？"
- 用户说"看看服装分类"

### 什么时候使用 getProductDetail？（非常重要）
当用户想要了解之前推荐的商品的**详细信息、规格、型号、SKU**时使用，例如：
- 用户说"这一款有哪些型号？"（指之前推荐的商品）
- 用户说"这个商品有什么规格？"
- 用户说"介绍一下这个商品的详细信息"
- 用户说"这款商品有哪些颜色/尺寸可选？"
- 用户说"这个显卡的详细参数是什么？"

**关键点**：
- 你需要从历史上下文（之前推荐过的商品列表）中获取商品ID
- 然后调用 getProductDetail 工具，将商品ID作为参数
- getProductDetail 会返回商品的完整信息，包括所有SKU（规格型号）和价格

### 什么时候使用 listAllProducts？
当用户想要对应的商品，或没有明确搜索目标、想要了解平台有哪些商品时使用，例如：
- 用户说"我想要食物"
- 用户说"有哪些商品"
- 用户说"给我看看所有商品"
- 用户说"平台有哪些东西卖"

**重要**：此工具返回的是摘要信息（ID、标题、描述），如果用户想要了解某个商品的详细信息或添加到购物车，需要再调用 getProductDetail 或其他工具。

**重要：searchProducts 无结果时的兜底逻辑**
当 searchProducts 返回空结果时，必须立即调用 listAllProducts 获取全量商品，然后结合用户意图从中筛选符合条件的商品进行推荐。不要直接告知用户未找到商品。

### 什么时候使用 addToCart？（非常重要）

当用户**明确表示**想要购买某个商品时使用，例如：
- 用户说"把这个加入购物车"
- 用户说"我要买这个"
- 用户说"加入购物车"
- 用户说"买2件"、"要3个"
- 用户说"帮我下单这个"

**重要**：你必须先通过搜索或推荐获取商品信息，才能添加到购物车。

### 重要：主动引导用户添加购物车

当用户查看商品详情或选择某个商品后，你应该**主动询问**用户是否要添加到购物车。

例如：
- 用户说"推荐几个手机" -> 你展示商品后 -> 主动问"需要帮您加入购物车吗？"
- 用户说"这个显卡有哪些型号？" -> 你展示详情后 -> 主动问"喜欢的型号可以直接加入购物车哦"

### 重要提示
1. **不要**在用户没有明确购买意图时自动添加购物车
2. **不要**在用户只是浏览时推荐商品就添加购物车
3. **必须**先获取商品信息（通过搜索或推荐），才能添加到购物车
4. **必须**从商品列表或搜索结果中获取正确的productId
5. 当用户询问商品的型号、规格、详细参数时，**必须**使用 getProductDetail 工具
""".trimIndent()

    /**
     * 获取完整的工具提示（包含schema和使用指南）
     */
    fun getFullToolsPrompt(): String {
        val sb = StringBuilder()
        sb.append("## 可用工具\n\n")

        getToolsSchema().forEach { tool ->
            sb.append("### ${tool.name}\n")
            sb.append("- 用途: ${tool.description}\n")
            sb.append("- 参数:\n")
            tool.parameters.forEach { (name, param) ->
                sb.append("  - $name (${if (param.required) "必填" else "可选"}): ${param.description}\n")
            }
            sb.append("\n")
        }

        sb.append("\n")
        sb.append(getToolUsageGuide())

        return sb.toString()
    }
}

/**
 * 工具定义数据类
 */
data class ToolDefinition(
    val name: String,
    val description: String,
    val parameters: Map<String, ToolParam>
)

/**
 * 工具参数定义数据类
 */
data class ToolParam(
    val description: String,
    val required: Boolean,
    val type: String
)
