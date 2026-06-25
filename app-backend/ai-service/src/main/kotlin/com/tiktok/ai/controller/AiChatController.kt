package com.tiktok.ai.controller

import com.tiktok.ai.dto.*
import com.tiktok.ai.service.AiChatService
import com.tiktok.common.model.ApiResponse
import org.springframework.web.bind.annotation.*
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RestController
@RequestMapping("/api/v1/ai")
class AiChatController(
    private val aiChatService: AiChatService
) {
    /**
     * 发送消息（非流式响应）
     */
    @PostMapping("/chat")
    fun chat(@RequestBody request: ChatRequest): ApiResponse<AiChatResponseDto> {
        val response = aiChatService.chat(request)
        return ApiResponse.success(response)
    }

    /**
     * 获取用户的会话列表
     */
    @GetMapping("/sessions")
    fun getSessions(
        @RequestParam("userId") userId: Long? = null,
        @RequestHeader("X-User-Id") headerUserId: Long? = null
    ): ApiResponse<List<ChatSessionDto>> {
        val actualUserId = userId ?: headerUserId ?: throw IllegalArgumentException("缺少用户ID")
        val sessions = aiChatService.getUserSessions(actualUserId)
        return ApiResponse.success(sessions)
    }

    /**
     * 获取会话的历史消息
     */
    @GetMapping("/sessions/{sessionId}/messages")
    fun getSessionMessages(
        @PathVariable sessionId: Long,
        @RequestParam("userId") userId: Long? = null,
        @RequestHeader("X-User-Id") headerUserId: Long? = null
    ): ApiResponse<List<ChatMessageDto>> {
        val actualUserId = userId ?: headerUserId ?: throw IllegalArgumentException("缺少用户ID")
        // 可以在这里验证 sessionId 是否属于该用户
        val messages = aiChatService.getSessionMessages(sessionId)
        return ApiResponse.success(messages)
    }

    /**
     * 删除会话
     */
    @DeleteMapping("/sessions/{sessionId}")
    fun deleteSession(
        @PathVariable sessionId: Long,
        @RequestParam("userId") userId: Long? = null,
        @RequestHeader("X-User-Id") headerUserId: Long? = null
    ): ApiResponse<Unit> {
        val actualUserId = userId ?: headerUserId ?: throw IllegalArgumentException("缺少用户ID")
        // 可以在这里验证 sessionId 是否属于该用户
        aiChatService.deleteSession(sessionId)
        return ApiResponse.success(null, "会话已删除")
    }

    /**
     * 创建新会话
     */
    @PostMapping("/sessions")
    fun createSession(
        @RequestParam("userId") userId: Long? = null,
        @RequestHeader("X-User-Id") headerUserId: Long? = null
    ): ApiResponse<ChatSessionDto> {
        val actualUserId = userId ?: headerUserId ?: throw IllegalArgumentException("缺少用户ID")
        val session = aiChatService.createNewSession(actualUserId)
        return ApiResponse.success(session, "新会话已创建")
    }

    /**
     * 更新会话标题
     */
    @PutMapping("/sessions/{sessionId}/title")
    fun updateSessionTitle(
        @PathVariable sessionId: Long,
        @RequestBody request: UpdateSessionTitleRequest,
        @RequestParam("userId") userId: Long? = null,
        @RequestHeader("X-User-Id") headerUserId: Long? = null
    ): ApiResponse<ChatSessionDto> {
        val actualUserId = userId ?: headerUserId ?: throw IllegalArgumentException("缺少用户ID")
        val session = aiChatService.updateSessionTitle(sessionId, actualUserId, request.title)
        return ApiResponse.success(session, "会话标题已更新")
    }
}
