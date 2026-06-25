package com.tiktok.ai.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.tiktok.ai.dto.*
import com.tiktok.ai.entity.AiChatMessage
import com.tiktok.ai.entity.AiChatSession
import com.tiktok.ai.prompt.SystemPrompt
import com.tiktok.ai.repository.AiChatMessageRepository
import com.tiktok.ai.repository.AiChatSessionRepository
import org.slf4j.LoggerFactory
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.chat.messages.AssistantMessage
import org.springframework.ai.chat.messages.SystemMessage
import org.springframework.ai.chat.messages.UserMessage
import org.springframework.stereotype.Service
import java.time.LocalDateTime

/**
 * AI 聊天服务
 * 流程：用户消息 -> LLM意图识别 -> 执行工具 -> 结果回传LLM判断（最多3轮）
 *     -> 整合所有工具结果 -> 最终LLM生成回复 -> 返回用户
 */
@Service
class AiChatService(
    private val chatClient: ChatClient,
    private val sessionRepository: AiChatSessionRepository,
    private val messageRepository: AiChatMessageRepository,
    private val intentClassifier: IntentClassifier,
    private val systemPrompt: String
) {
    private val logger = LoggerFactory.getLogger(AiChatService::class.java)
    private val objectMapper = ObjectMapper()

    fun chat(request: ChatRequest): AiChatResponseDto {
        val userId = request.userId
        val userMessage = request.message

        // 获取或创建会话
        val session = if (request.sessionId != null) {
            sessionRepository.findById(request.sessionId).orElseThrow {
                IllegalArgumentException("会话不存在，sessionId: ${request.sessionId}")
            }
        } else {
            createSessionEntity(userId)
        }

        val isFirstMessage = messageRepository.findBySessionIdOrderByCreatedAtAsc(session.id).isEmpty()

        // 保存用户消息
        val userMsgEntity = AiChatMessage(
            sessionId = session.id,
            role = "USER",
            content = userMessage
        )
        messageRepository.save(userMsgEntity)

        // 获取历史消息
        val historyMessages = messageRepository.findBySessionIdOrderByCreatedAtAsc(session.id)

        logger.info("========== AI Chat Request ==========")
        logger.info("User ID: $userId")
        logger.info("User Message: $userMessage")
        logger.info("History Messages Count: ${historyMessages.size}")

        // ====== 核心：LLM意图识别 + 多轮工具调用（最多3轮） ======
        val toolResult = intentClassifier.classifyAndExecute(userMessage, historyMessages.toList(), maxRounds = 3)

        logger.info("Tool loop complete. Total tool calls: ${toolResult.toolResults.size}")
        toolResult.toolResults.forEachIndexed { index, tr ->
            logger.info("Tool[$index]: ${tr.toolName}, success=${tr.success}")
        }

        // ====== 整合所有工具结果，发给最终 LLM 生成回复 ======
        // 检查是否只包含 addToCart 操作（加入购物车不需要存储商品数据）
        val onlyAddToCart = toolResult.toolResults.isNotEmpty() &&
            toolResult.toolResults.all { it.toolName == "addToCart" }

        val (responseContent: String, extractedProducts: List<ProductCardDto>) = if (toolResult.toolResults.isNotEmpty()) {
            // 有工具调用结果，构建包含真实数据的 prompt
            val dataPrompt = intentClassifier.buildDataPrompt(toolResult.toolResults)

            // 只有非 addToCart 操作才提取商品数据
            val products = if (onlyAddToCart) {
                emptyList()
            } else {
                intentClassifier.generateStructuredOutput(toolResult.toolResults).products
            }
            logger.info("Structured output: ${products.size} products (onlyAddToCart=$onlyAddToCart)")

            // 生成文字回复
            val textResponse = generateTextResponse(userMessage, historyMessages.toList(), systemPrompt, dataPrompt)
            Pair(textResponse, products)
        } else {
            // 无工具调用，普通对话
            val textResponse = generateConversationResponse(userMessage, historyMessages.toList(), systemPrompt)
            Pair(textResponse, emptyList<ProductCardDto>())
        }

        logger.info("========== AI Chat Response Complete ==========")
        logger.info("Full Response: ${responseContent.take(300)}")
        logger.info("Products: ${extractedProducts.size}")
        logger.info("================================================")

        // 从响应中移除 JSON 部分，只保留文字
        val cleanContent = removeJsonFromContent(responseContent)

        // 保存AI响应到数据库（包装成 {"products": [...]} 格式，与解析逻辑保持一致）
        val productsJson = if (extractedProducts.isNotEmpty()) {
            objectMapper.writeValueAsString(mapOf("products" to extractedProducts))
        } else null

        val assistantMessage = AiChatMessage(
            sessionId = session.id,
            role = "ASSISTANT",
            content = cleanContent,
            products = productsJson
        )
        messageRepository.save(assistantMessage)

        // 更新会话标题
        if (isFirstMessage) {
            session.title = if (userMessage.length > 30) {
                userMessage.substring(0, 30) + "..."
            } else {
                userMessage
            }
        }
        session.updatedAt = LocalDateTime.now()
        sessionRepository.save(session)

        return AiChatResponseDto(
            data = cleanContent,
            sessionId = session.id,
            products = extractedProducts.ifEmpty { null }
        )
    }

    /**
     * 生成纯文字回复（由结构化输出层提供商品数据）
     */
    private fun generateTextResponse(
        userMessage: String,
        historyMessages: List<AiChatMessage>,
        systemPrompt: String,
        dataPrompt: String
    ): String {
        val messages = mutableListOf<org.springframework.ai.chat.messages.Message>()

        historyMessages.forEach { msg ->
            when (msg.role) {
                "USER" -> messages.add(UserMessage(msg.content))
                "ASSISTANT" -> messages.add(AssistantMessage(msg.content))
            }
        }

        // 构建文字回复的 prompt（不要求输出 JSON）
        // 只保留最近10轮对话（每轮2条消息）
        val recentHistory = historyMessages.takeLast(20)
        val textPrompt = buildString {
            appendLine(systemPrompt)
            appendLine()
            appendLine("## 对话历史（最近10轮）")
            recentHistory.forEach { msg ->
                val role = if (msg.role == "USER") "用户" else "助手"
                appendLine("$role: ${msg.content}")
            }
            appendLine()
            appendLine("## 用户当前消息")
            appendLine(userMessage)
            appendLine()
            // 只保留数据规则，移除 JSON 格式要求
            val lines = dataPrompt.lines()
            val jsonRuleIndex = lines.indexOfFirst { it.contains("必须包含完整的 JSON 数据") }
            if (jsonRuleIndex > 0) {
                lines.take(jsonRuleIndex).forEach { appendLine(it) }
            } else {
                append(dataPrompt)
            }
        }

        messages.add(SystemMessage(textPrompt))
        messages.add(UserMessage(userMessage))

        return try {
            chatClient.prompt()
                .messages(messages)
                .call()
                .chatResponse()
                ?.result
                ?.output
                ?.text
                ?: "抱歉，未获取到有效回复"
        } catch (e: Exception) {
            logger.error("Generate text response error", e)
            "抱歉，发生了错误: ${e.message}"
        }
    }

    /**
     * 无工具结果时：普通对话直接发 LLM
     */
    private fun generateConversationResponse(
        userMessage: String,
        historyMessages: List<AiChatMessage>,
        systemPrompt: String
    ): String {
        val messages = mutableListOf<org.springframework.ai.chat.messages.Message>()
        messages.add(SystemMessage(systemPrompt))

        historyMessages.forEach { msg ->
            when (msg.role) {
                "USER" -> messages.add(UserMessage(msg.content))
                "ASSISTANT" -> messages.add(AssistantMessage(msg.content))
            }
        }

        messages.add(UserMessage(userMessage))

        return try {
            chatClient.prompt()
                .messages(messages)
                .call()
                .chatResponse()
                ?.result
                ?.output
                ?.text
                ?: "抱歉，未获取到有效回复"
        } catch (e: Exception) {
            logger.error("Generate conversation response error", e)
            "抱歉，发生了错误: ${e.message}"
        }
    }

    // ==================== 辅助方法 ====================

    private fun extractProductsFromResponse(responseText: String, products: MutableList<ProductCardDto>) {
        try {
            // 1. 先尝试匹配 products 数组格式
            var jsonStr = findJsonInText(responseText, "products")
            if (jsonStr.isEmpty()) {
                // 2. 尝试匹配代码块中的 products 数组
                val codeBlockPattern = Regex("""```(?:json)?\s*(\{.*?"products".*?\})\s*```""", RegexOption.DOT_MATCHES_ALL)
                codeBlockPattern.find(responseText)?.let { jsonStr = it.groupValues[1] }
            }
            if (jsonStr.isEmpty()) {
                // 3. 尝试匹配单个商品对象（来自 getProductById）
                jsonStr = findSingleProductJson(responseText)
            }

            if (jsonStr.isNotEmpty()) {
                logger.info("Found products JSON: ${jsonStr.take(500)}")
                val fixedJson = fixJsonFormat(jsonStr)
                val parsed = parseProductsFromRawResult(fixedJson)
                products.addAll(parsed)
                logger.info("Extracted ${parsed.size} products")
            }
        } catch (e: Exception) {
            logger.error("Extract products error", e)
        }
    }

    /**
     * 尝试从文本中提取单个商品 JSON 对象
     */
    private fun findSingleProductJson(text: String): String {
        val pattern = Regex("""\{[^{}]*?"id"\s*:\s*\d+[^{}]*?"title"\s*:\s*"[^"]*"[^{}]*\}""", RegexOption.DOT_MATCHES_ALL)
        return pattern.find(text)?.let { """{"products": [${it.value}]}""" } ?: ""
    }

    private fun findJsonInText(text: String, key: String): String {
        // 先尝试匹配 products 数组格式
        val arrayPattern = Regex("""\{"$key":\s*\[.*?\](,\s*"title":\s*"[^"]*")?\}""", RegexOption.DOT_MATCHES_ALL)
        arrayPattern.find(text)?.let { return it.value }

        // 如果是单个商品对象（来自 getProductById），直接提取
        if (key == "products") {
            val singleProductPattern = Regex("""\{[^{}]*"id"\s*:\s*\d+[^{}]*"title"\s*:[^{}]*\}""", RegexOption.DOT_MATCHES_ALL)
            singleProductPattern.find(text)?.let { return """{"products": [${it.value}]}""" }
        }

        return ""
    }

    private fun parseProductsFromRawResult(rawResult: String): List<ProductCardDto> {
        val products = mutableListOf<ProductCardDto>()
        try {
            val jsonNode = objectMapper.readTree(rawResult)

            // 尝试从 products 数组中解析
            val productsArray = jsonNode.get("products")
            if (productsArray != null && productsArray.isArray) {
                for (productNode in productsArray) {
                    products.add(parseProductNode(productNode))
                }
            } else if (jsonNode.has("id") && jsonNode.has("title")) {
                // 直接是单个商品对象（来自 getProductById）
                products.add(parseProductNode(jsonNode))
            }
        } catch (e: Exception) {
            logger.error("Parse products error", e)
        }
        return products
    }

    private fun parseProductNode(productNode: com.fasterxml.jackson.databind.JsonNode): ProductCardDto {
        return ProductCardDto(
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
    }

    private fun removeJsonFromContent(content: String): String {
        var result = content
        result = result.replace(Regex("""```json\s*\{.*?\}\s*```""", RegexOption.DOT_MATCHES_ALL), "")
        result = result.replace(Regex("""\{\s*"products":\s*\[.*?\](,\s*"title":\s*"[^"]*")?\s*\}""", RegexOption.DOT_MATCHES_ALL), "")
        result = result.replace(Regex("""\n{3,}"""), "\n\n")
        return result.trim()
    }

    private fun fixJsonFormat(jsonStr: String): String {
        var fixed = jsonStr.trim()
        try {
            objectMapper.readTree(fixed)
            return fixed
        } catch (e: Exception) { /* continue */ }

        val openBrackets = fixed.count { it == '[' || it == '{' }
        val closeBrackets = fixed.count { it == ']' || it == '}' }
        if (openBrackets > closeBrackets) {
            val missing = openBrackets - closeBrackets
            repeat(missing) {
                fixed = fixed.trimEnd().let {
                    if (it.endsWith(",")) it.dropLast(1) + "]" else it + "]"
                }
            }
        }
        if (!fixed.startsWith("{")) fixed = "{$fixed"
        fixed = fixed.replace(Regex(",\\s*([}\\]])"), "$1")
        fixed = fixed.replace(Regex("(\\w+)\":"), "\"$1\":")
        fixed = fixed.replace("「", "\"").replace("」", "\"")
        return fixed
    }

    fun getUserSessions(userId: Long): List<ChatSessionDto> {
        return sessionRepository.findByUserIdOrderByUpdatedAtDesc(userId).map { session ->
            ChatSessionDto(
                id = session.id, userId = session.userId, title = session.title,
                createdAt = session.createdAt, updatedAt = session.updatedAt
            )
        }
    }

    fun getSessionMessages(sessionId: Long): List<ChatMessageDto> {
        return messageRepository.findBySessionIdOrderByCreatedAtAsc(sessionId).map { msg ->
            val products: List<ProductCardDto>? = msg.products?.let { parseProductsFromRawResult(it) }?.takeIf { it.isNotEmpty() }
            ChatMessageDto(
                id = msg.id, sessionId = msg.sessionId, role = msg.role,
                content = msg.content, products = products, createdAt = msg.createdAt
            )
        }
    }

    fun deleteSession(sessionId: Long) {
        messageRepository.deleteBySessionId(sessionId)
        sessionRepository.deleteById(sessionId)
    }

    private fun createSessionEntity(userId: Long): AiChatSession {
        return sessionRepository.save(AiChatSession(userId = userId, title = "New Chat"))
    }

    fun createNewSession(userId: Long): ChatSessionDto {
        val session = createSessionEntity(userId)
        return ChatSessionDto(
            id = session.id, userId = session.userId, title = session.title,
            createdAt = session.createdAt, updatedAt = session.updatedAt
        )
    }

    fun updateSessionTitle(sessionId: Long, userId: Long, newTitle: String): ChatSessionDto {
        val session = sessionRepository.findById(sessionId)
            .orElseThrow { IllegalArgumentException("会话不存在") }
        check(session.userId == userId) { "无权修改此会话" }
        session.title = newTitle
        session.updatedAt = LocalDateTime.now()
        val updated = sessionRepository.save(session)
        return ChatSessionDto(
            id = updated.id, userId = updated.userId, title = updated.title,
            createdAt = updated.createdAt, updatedAt = updated.updatedAt
        )
    }
}
