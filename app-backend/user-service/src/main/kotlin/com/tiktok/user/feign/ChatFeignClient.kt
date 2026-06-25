package com.tiktok.user.feign

import com.tiktok.common.model.ApiResponse
import org.springframework.cloud.openfeign.FeignClient
import org.springframework.web.bind.annotation.*

/**
 * 与 chat-service 的 Feign 客户端（内部调用）
 */
@FeignClient(name = "chat-service")
interface ChatFeignClient {

    /**
     * 更新聊天状态（用于取消拉黑时恢复聊天状态）
     * 注意：chat-service 的 ChatController 使用了 @RequestMapping("/chat")，所以需要加 /chat 前缀
     */
    @PutMapping("/chat/chat/status/{userId}/{otherUserId}")
    fun updateChatStatus(
        @PathVariable("userId") userId: Long,
        @PathVariable("otherUserId") otherUserId: Long,
        @RequestParam("status") status: String
    ): ApiResponse<String>
}
