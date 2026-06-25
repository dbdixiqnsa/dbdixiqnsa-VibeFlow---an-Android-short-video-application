package com.tiktok.ai.config

import com.tiktok.ai.function.MallFunctionCaller
import com.tiktok.ai.prompt.SystemPrompt
import com.tiktok.ai.service.CartService
import com.tiktok.ai.service.MallDataService
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.openai.OpenAiChatModel
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class AiChatConfig {

    @Bean
    fun mallFunctionCaller(mallDataService: MallDataService, cartService: CartService): MallFunctionCaller {
        return MallFunctionCaller(mallDataService, cartService)
    }

    @Bean
    fun chatClient(
        chatModel: OpenAiChatModel,
        systemPrompt: String
    ): ChatClient {
        // ChatClient 不再携带工具，工具调用由 IntentClassifier 控制
        return ChatClient.builder(chatModel)
            .defaultSystem(systemPrompt)
            .build()
    }

    @Bean
    fun systemPrompt(): String {
        return SystemPrompt.getPrompt()
    }
}
