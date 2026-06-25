package com.tiktok.ai.service

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.databind.ObjectMapper
import com.tiktok.ai.dto.ProductCardDto
import com.tiktok.ai.entity.AiChatMessage
import com.tiktok.ai.function.*
import org.slf4j.LoggerFactory
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.chat.messages.AssistantMessage
import org.springframework.ai.chat.messages.SystemMessage
import org.springframework.ai.chat.messages.UserMessage
import org.springframework.stereotype.Service

/**
 * 基于 LLM 的意图识别与多轮工具调用服务
 * 流程：LLM意图分类 -> 执行工具 -> 结果回传LLM -> 继续判断是否调用工具（最多3轮） -> 最终整合结果
 */
@Service
class IntentClassifier(
    private val chatClient: ChatClient,
    private val mallFunctionCaller: MallFunctionCaller,
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(IntentClassifier::class.java)

    /** LLM 返回的工具调用指令 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class ToolCallInstruction(
        @JsonProperty("tool_name") val toolName: String?,
        @JsonProperty("tool_args") val toolArgs: Map<String, Any?>?,
        @JsonProperty("reason") val reason: String?,
        @JsonProperty("no_more_tools") val noMoreTools: Boolean?
    ) {
        companion object {
            fun noTool(reason: String = "无需调用工具") = ToolCallInstruction(null, null, reason, true)
        }
    }

    /** 工具调用结果记录 */
    data class ToolResult(
        val toolName: String,
        val args: Map<String, Any?>,
        val result: String,
        val success: Boolean
    )

    /** 最终整合结果 */
    data class FinalResult(
        val toolResults: List<ToolResult>,
        val textResponse: String,
        val productsJson: String?
    )

    private val intentSystemPrompt = """
你是"芝士"购物助手的意图分类专家。你的职责是分析用户的最新一句话，判断用户想要什么，并决定是否需要调用工具。

## 可用工具

### 1. recommendProducts(keyword: string?, limit: int?)
- 使用场景：用户想要推荐、热销、热门商品时使用
- 例如："有什么推荐"、"推荐几个"、"热销商品"
- keyword：搜索关键词（可选），limit：返回数量（默认10）

### 2. searchProducts(keyword: string, limit: int?)
- 使用场景：用户有明确的购买意向或搜索目标时使用
- 例如："我想买手机"、"搜索耳机"、"有没有白色的T恤"
- keyword：搜索关键词，limit：返回数量（默认10）

### 3. getProductById(productId: long)
- 使用场景：**当用户提到具体的商品ID时**，或需要从历史对话中找到商品ID时使用
- 例如："商品ID为5的商品"、"刚才推荐的第3个"、"这个商品"
- 注意：商品ID是唯一的，比商品名称更准确可靠。优先使用搜索结果或推荐结果中的ID。

### 4. searchCategories(keyword: string?)
- 使用场景：用户想浏览或搜索商品分类
- 例如："有哪些分类"、"看看分类"、"数码产品分类"

### 5. addToCart(productId: long, skuId: long?, quantity: int?)
- 使用场景：用户明确表示要将商品加入购物车
- 例如："加入购物车"、"我要买这个"、"添加到购物车"
- 注意：需要知道 skuId（来自 getProductById 的结果）

### 6. listAllProducts(limit: int?)
- 使用场景：当其他搜索工具返回空结果时的兜底，或用户想看全量商品
- 例如："看看都有什么商品"、"全部商品列表"

## 判断规则

1. 如果用户询问商品、价格、推荐、搜索等购物相关问题 -> 必须调用工具
2. 如果用户只是闲聊、寒暄、问候 -> 不调用工具，noMoreTools=true
3. **如果用户说"加入购物车" -> 调用 addToCart（需要 skuId）**
4. **如果用户问"这个/那个/刚才的/推荐列表里的"商品详情**：
   - 优先从历史工具结果中找商品ID
   - 如果历史结果中有商品ID，直接调用 getProductById
   - 如果不确定ID，先调用 searchProducts 搜索商品名称，再获取详情
5. **如果用户提到具体的商品ID（如"商品5"、"ID=3"）-> 直接调用 getProductById**
6. 如果用户说"有没有XX"且没有明确ID -> 调用 searchProducts
7. 如果用户说"推荐/有什么" -> 调用 recommendProducts
8. **如果用户询问"我的购物车有什么"、"查看购物车"、"修改购物车数量"、"删除购物车商品"等** -> 不调用工具，noMoreTools=true，直接告知用户为了确保用户隐私，无法查看。

## 重要提示

**历史结果中的商品ID是最可靠的**：
- 推荐/搜索结果中的 "id" 字段就是商品ID
- 不要尝试"猜测"或"推理"商品ID，必须使用历史结果中明确给出的ID
- 如果历史结果中没有明确ID，先用 searchProducts 搜索

**功能限制**：
- 本助手**不支持**查看购物车、修改购物车商品数量、删除购物车商品等操作
- 只能帮用户添加商品到购物车
- 如果用户询问这些功能，reason 中应说明"用户询问的功能暂不支持"

## 输出格式

请用以下 JSON 格式输出你的判断（不要输出其他内容）：

{
  "tool_name": "工具名称（字符串，不调用时为 null）",
  "tool_args": {"参数名": "参数值"},
  "reason": "判断理由",
  "no_more_tools": false 或 true
}

**重要**：
- 如果不需要调用工具，tool_name 为 null，no_more_tools 为 true
- 如果需要调用工具，no_more_tools 为 false（表示调用完工具后还需要继续判断）
- 只在当前轮次调用一个工具，不要一次输出多个工具调用
- 请基于用户当前消息和完整对话历史做出判断
""".trimIndent()

    /**
     * 执行完整的意图识别 + 多轮工具调用流程
     * @param userMessage 最新用户消息
     * @param historyMessages 历史对话消息
     * @param maxRounds 最大工具调用轮数（默认3）
     * @return FinalResult 包含所有工具结果和最终文本
     */
    fun classifyAndExecute(userMessage: String, historyMessages: List<AiChatMessage>, maxRounds: Int = 3): FinalResult {
        val toolResults = mutableListOf<ToolResult>()
        var currentUserMessage = userMessage
        var finalTextResponse = ""
        var productsJson: String? = null

        logger.info("========== Intent + Tool Loop Start ==========")
        logger.info("User Message: $userMessage")
        logger.info("Max rounds: $maxRounds")

        for (round in 1..maxRounds) {
            logger.info("--- Round $round ---")

            // 1. 构建意图分类消息
            val messages = buildIntentMessages(currentUserMessage, historyMessages, toolResults, round)

            // 2. 调用 LLM 获取意图
            val instruction = classifyIntent(messages)
            logger.info("LLM Intent: toolName=${instruction.toolName}, reason=${instruction.reason}, noMore=${instruction.noMoreTools}")

            // 3. 如果不需要工具，结束循环
            if (instruction.toolName == null || instruction.noMoreTools == true) {
                if (instruction.reason != null) {
                    finalTextResponse = instruction.reason
                }
                break
            }

            // 4. 执行工具
            val toolResult = executeTool(instruction.toolName, instruction.toolArgs ?: emptyMap())
            toolResults.add(toolResult)
            logger.info("Tool executed: ${toolResult.toolName}, success=${toolResult.success}, resultLen=${toolResult.result.length}")

            // 5. 如果工具返回空或失败，不再继续调用
            if (!toolResult.success || toolResult.result.isBlank() ||
                toolResult.result == "未找到相关商品" ||
                toolResult.result == "暂无推荐商品" ||
                toolResult.result == "商品列表获取失败: 商品列表获取失败") {
                logger.info("Tool returned empty/failure, breaking loop")
                break
            }

            // 6. 将工具结果作为新的用户消息，继续下一轮意图判断
            currentUserMessage = "根据上一轮的工具执行结果，继续判断是否需要调用更多工具。\n\n上一轮工具 ${toolResult.toolName} 的执行结果：\n${toolResult.result}\n\n如果结果已经足够满足用户需求，请返回 no_more_tools=true。如果用户还需要更多信息，再决定是否调用下一个工具。"
        }

        logger.info("========== Tool Loop End, $maxRounds rounds ==========")
        logger.info("Total tool calls: ${toolResults.size}")

        return FinalResult(
            toolResults = toolResults,
            textResponse = finalTextResponse,
            productsJson = productsJson
        )
    }

    /**
     * 调用 LLM 进行意图分类
     */
    private fun classifyIntent(messages: List<org.springframework.ai.chat.messages.Message>): ToolCallInstruction {
        return try {
            val response = chatClient.prompt()
                .messages(messages)
                .call()
                .chatResponse()
                ?.result
                ?.output
                ?.text
                ?.trim() ?: ""

            logger.info("LLM Intent Response: ${response.take(500)}")

            // 解析 JSON - 找到包含 { 到最后一个 } 之间的完整 JSON
            val jsonStr = cleanJsonResponse(response)

            if (jsonStr.isNotEmpty()) {
                logger.info("Extracted JSON: ${jsonStr.take(200)}")
                objectMapper.readValue(jsonStr, ToolCallInstruction::class.java)
            } else {
                logger.warn("Cannot parse intent JSON, fallback to no tool")
                ToolCallInstruction.noTool("无法解析意图，返回兜底回复")
            }
        } catch (e: Exception) {
            logger.error("Intent classification error", e)
            ToolCallInstruction.noTool("意图分类出错: ${e.message}")
        }
    }

    /**
     * 构建意图分类的消息列表
     */
    private fun buildIntentMessages(
        userMessage: String,
        historyMessages: List<AiChatMessage>,
        toolResults: List<ToolResult>,
        round: Int
    ): List<org.springframework.ai.chat.messages.Message> {
        val messages = mutableListOf<org.springframework.ai.chat.messages.Message>()
        messages.add(SystemMessage(intentSystemPrompt))

        // 添加历史对话和商品信息（只保留最近10轮）
        val contextBuilder = StringBuilder()
        contextBuilder.appendLine("## 对话历史（最近10轮）")
        val recentMessages = historyMessages.takeLast(20) // 每轮2条消息，所以取20条
        recentMessages.forEach { msg ->
            val role = if (msg.role == "USER") "用户" else "助手"
            contextBuilder.appendLine("$role: ${msg.content}")
            // 如果消息包含商品信息，需要告知 LLM
            val productsJson = msg.products
            if (productsJson != null && productsJson.isNotBlank()) {
                contextBuilder.appendLine("[助手商品推荐]: $productsJson")
            }
        }

        // 添加已执行的工具结果（完整内容，不要截断）
        if (toolResults.isNotEmpty()) {
            contextBuilder.appendLine("\n## 已执行的工具调用")
            toolResults.forEachIndexed { index, tr ->
                contextBuilder.appendLine("工具${index + 1} [${tr.toolName}]: ${tr.result}")
            }
        }

        val context = contextBuilder.toString()
        logger.info("=== Intent Context (length=${context.length}) ===\n${context.take(1000)}")

        messages.add(SystemMessage(context))

        // 当前用户消息
        if (round == 1) {
            messages.add(UserMessage("## 用户当前消息\n${userMessage}\n\n请判断用户意图并决定是否调用工具。"))
        } else {
            messages.add(UserMessage("请根据当前状态判断是否还需要调用工具。"))
        }

        return messages
    }

    /**
     * 执行具体的工具
     */
    private fun executeTool(toolName: String, args: Map<String, Any?>): ToolResult {
        return try {
            val result: String = when (toolName) {
                "recommendProducts" -> {
                    mallFunctionCaller.recommendProducts(
                        RecommendProductsRequest(
                            keyword = args["keyword"] as? String,
                            limit = (args["limit"] as? Number)?.toInt()
                        )
                    )
                }
                "searchProducts" -> {
                    mallFunctionCaller.searchProducts(
                        SearchProductsRequest(
                            keyword = (args["keyword"] as? String) ?: "",
                            limit = (args["limit"] as? Number)?.toInt()
                        )
                    )
                }
                "getProductDetail", "getProductById" -> {
                    mallFunctionCaller.getProductById(
                        GetProductByIdRequest(
                            productId = (args["productId"] as? Number)?.toLong() ?: 0L
                        )
                    )
                }
                "addToCart" -> {
                    mallFunctionCaller.addToCart(
                        AddToCartRequest(
                            productId = (args["productId"] as? Number)?.toLong() ?: 0L,
                            skuId = (args["skuId"] as? Number)?.toLong(),
                            quantity = (args["quantity"] as? Number)?.toInt()
                        )
                    )
                }
                "searchCategories" -> {
                    mallFunctionCaller.searchCategories(
                        SearchCategoriesRequest(keyword = args["keyword"] as? String)
                    )
                }
                "listAllProducts" -> {
                    mallFunctionCaller.listAllProducts(
                        ListAllProductsRequest(limit = (args["limit"] as? Number)?.toInt())
                    )
                }
                else -> "未知工具: $toolName"
            }
            ToolResult(toolName, args, result, true)
        } catch (e: Exception) {
            logger.error("Tool execution error: $toolName", e)
            ToolResult(toolName, args, "工具执行失败: ${e.message}", false)
        }
    }

    /**
     * 清理 LLM 返回的 JSON（去掉 markdown 代码块等）
     */
    private fun cleanJsonResponse(response: String): String {
        var cleaned = response.trim()

        // 去掉 ```json 和 ``` 等标记
        cleaned = cleaned.replace(Regex("""```json\s*"""), "")
        cleaned = cleaned.replace(Regex("""```\s*"""), "")

        // 找到第一个 { 和最后一个 }
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')

        if (firstBrace < 0) {
            logger.warn("No JSON object found in response")
            return ""
        }

        // 如果没有找到 }，说明 JSON 可能被截断了
        if (lastBrace <= firstBrace) {
            // 尝试智能补全 JSON
            cleaned = cleaned.substring(firstBrace)
            cleaned = tryCompleteJson(cleaned)
        } else {
            cleaned = cleaned.substring(firstBrace, lastBrace + 1)
        }

        return cleaned
    }

    /**
     * 尝试补全不完整的 JSON
     */
    private fun tryCompleteJson(json: String): String {
        var completed = json
        val openBraces = completed.count { it == '{' }
        val closeBraces = completed.count { it == '}' }

        // 补全缺失的 }
        val missing = openBraces - closeBraces
        if (missing > 0) {
            repeat(missing) {
                // 找到最后一个逗号或 } 的位置，在其后添加 }
                val lastValidPos = completed.indexOfLast { it == ',' || it == '}' }
                if (lastValidPos >= 0) {
                    completed = completed.substring(0, lastValidPos + 1) + "}"
                }
            }
            // 清理尾部可能多余的逗号
            completed = completed.replace(Regex(""",\s*$"""), "}")
        }

        return completed
    }

    /**
     * 整合多轮工具结果，提取商品 JSON
     */
    fun extractStructuredData(toolResults: List<ToolResult>): String? {
        var productsJson: String? = null

        for (tr in toolResults) {
            if (tr.result.contains("\"products\":")) {
                val match = Regex("""\{"products":\s*\[[\s\S]*?\](,\s*"title":\s*"[^"]*")?\}""")
                    .find(tr.result)
                if (match != null && productsJson == null) {
                    productsJson = match.value
                }
            }
        }

        return productsJson
    }

    /**
     * 生成用于发给最终 LLM 的数据 prompt
     */
    fun buildDataPrompt(toolResults: List<ToolResult>): String {
        if (toolResults.isEmpty()) return ""

        return buildString {
            appendLine("\n## 工具调用结果（必须严格基于此数据回复）")
            appendLine()
            toolResults.forEachIndexed { index, tr ->
                appendLine("【工具调用 $index: ${tr.toolName}】")
                appendLine(tr.result)
                appendLine()
            }
            appendLine("**强制规则**：")
            appendLine("1. 必须严格基于上述真实数据回复，严禁自行编造任何商品信息")
            appendLine("2. 只能展示上述数据中的商品，禁止添加或修改任何字段")
            appendLine("3. 商品的 id、title、price、sales、storeName 必须与上述数据完全一致")
            appendLine("4. 如果是加入购物车操作，直接告知用户结果即可")
            appendLine("5. 回复末尾必须包含完整的 JSON 数据：")
            appendLine("   - 商品数据：{\"products\": [...], \"title\": \"xxx\"}")
            appendLine("   - 操作结果：{\"success\": true/false, \"message\": \"...\"}")
        }
    }

    /**
     * 结构化输出层：将工具结果转换为结构化 JSON
     * 用 LLM 生成严格格式的 JSON，然后用 Jackson 解析
     */
    fun generateStructuredOutput(toolResults: List<ToolResult>): StructuredChatOutput {
        if (toolResults.isEmpty()) {
            return StructuredChatOutput(products = emptyList())
        }

        val structuredPrompt = buildString {
            appendLine("你是一个数据格式化助手。请根据以下工具调用结果，生成严格格式的 JSON 数据。")
            appendLine()
            appendLine("## 工具调用结果")
            toolResults.forEachIndexed { index, tr ->
                appendLine("工具${index + 1} [${tr.toolName}]:")
                appendLine(tr.result)
                appendLine()
            }
            appendLine("## 输出要求")
            appendLine("请生成以下格式的 JSON（必须严格遵循格式，不要包含任何其他文字）：")
            appendLine("""
            |{
            |  "products": [
            |    {
            |      "id": 商品ID（数字）,
            |      "title": "商品名称",
            |      "subtitle": "副标题（可为空字符串）",
            |      "price": "价格（字符串，如'299.00'）",
            |      "sales": "销量（字符串）",
            |      "rating": "评分（字符串）",
            |      "storeName": "店铺名称",
            |      "storeId": 店铺ID（数字）,
            |      "imageUrl": "图片URL（字符串，可为空）"
            |    }
            |  ]
            |}
            """.trimMargin())
            appendLine()
            appendLine("**重要**：")
            appendLine("- 只输出 JSON，不要包含任何解释性文字")
            appendLine("- 如果工具结果是商品详情，直接提取 id、title、price 等字段")
            appendLine("- 如果没有商品/商家数据，返回空数组 []")
        }

        logger.info("=== Generating structured output ===")

        val messages = listOf(
            SystemMessage(structuredPrompt),
            UserMessage("请根据上述工具结果，生成符合格式的 JSON 数据。只输出 JSON，不要输出其他文字。")
        )

        return try {
            val response = chatClient.prompt()
                .messages(messages)
                .call()
                .chatResponse()
                ?.result
                ?.output
                ?.text
                ?: ""

            logger.info("Structured output response: ${response.take(500)}")

            // 提取 JSON（去掉可能的 markdown 代码块）
            val jsonText = extractJsonFromResponse(response)
            parseStructuredOutput(jsonText)
        } catch (e: Exception) {
            logger.error("Generate structured output error", e)
            StructuredChatOutput(products = emptyList())
        }
    }

    /**
     * 从 LLM 响应中提取 JSON
     */
    private fun extractJsonFromResponse(response: String): String {
        // 去掉 markdown 代码块
        var text = response.trim()
        text = text.replace(Regex("""```json\s*"""), "")
        text = text.replace(Regex("""```\s*"""), "")
        text = text.trim()
        return text
    }

    /**
     * 解析结构化 JSON 输出
     */
    private fun parseStructuredOutput(jsonText: String): StructuredChatOutput {
        try {
            val node = objectMapper.readTree(jsonText)

            val products = mutableListOf<ProductCardDto>()
            val productsNode = node.get("products")
            if (productsNode != null && productsNode.isArray) {
                for (productNode in productsNode) {
                    products.add(
                        ProductCardDto(
                            id = productNode.get("id")?.asLong() ?: 0,
                            title = productNode.get("title")?.asText() ?: "未知商品",
                            subtitle = productNode.get("subtitle")?.asText(),
                            price = productNode.get("price")?.asText() ?: "¥0.00",
                            sales = productNode.get("sales")?.asText()?.replace(Regex("\\D"), "") ?: "0",
                            rating = productNode.get("rating")?.asText() ?: "0.0",
                            storeName = productNode.get("storeName")?.asText() ?: "店铺",
                            storeId = productNode.get("storeId")?.asLong() ?: 0,
                            imageUrl = productNode.get("imageUrl")?.asText()
                        )
                    )
                }
            }

            return StructuredChatOutput(products = products)
        } catch (e: Exception) {
            logger.error("Parse structured output error", e)
            return StructuredChatOutput(products = emptyList())
        }
    }
}

/**
 * 结构化输出数据类
 */
data class StructuredChatOutput(
    val products: List<ProductCardDto>
)
