package com.tiktok.interact.event

import com.tiktok.interact.feign.ChatServiceWrapper
import com.tiktok.interact.service.FollowService
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import java.util.concurrent.CompletableFuture

/**
 * 关注关系改变事件监听器
 * 负责推送用户关系变化到WebSocket，实时更新消息页面
 * 使用异步处理避免阻塞主线程
 * 注意：类必须是 open 的，以便 Spring 可以创建代理
 */
@Component
open class FollowStatusChangedEventListener(
    private val chatServiceWrapper: ChatServiceWrapper,
    private val followService: FollowService
) {
    private val logger = LoggerFactory.getLogger(FollowStatusChangedEventListener::class.java)

    @Async("taskExecutor")
    @EventListener
    open fun handleFollowStatusChanged(event: FollowStatusChangedEvent) {
        try {
            logger.debug("Handling follow status change: user ${event.userId} ${event.action} user ${event.otherUserId}")

            // 推送用户关系变化通知到WebSocket
            val relationType = when (event.action) {
                FollowAction.FOLLOW -> "follow"
                FollowAction.UNFOLLOW -> "unfollow"
                else -> "unknown"
            }

            // 并行通知两个用户
            val notifyFuture1 = CompletableFuture.runAsync {
                try {
                    chatServiceWrapper.notifyUserRelationChanged(event.otherUserId, relationType, event.userId)
                } catch (e: Exception) {
                    logger.warn("Failed to notify user ${event.otherUserId} about relation change", e)
                }
            }

            val notifyFuture2 = CompletableFuture.runAsync {
                try {
                    chatServiceWrapper.notifyUserRelationChanged(event.userId, relationType, event.otherUserId)
                } catch (e: Exception) {
                    logger.warn("Failed to notify user ${event.userId} about relation change", e)
                }
            }

            // 等待通知发送完成
            CompletableFuture.allOf(notifyFuture1, notifyFuture2).join()

            // 无论关注还是取消关注，都直接检查当前关系并更新聊天状态
            // 这样可以处理所有场景：关注、取消关注、回关等
            CompletableFuture.runAsync {
                checkAndUpdateChatStatus(event.userId, event.otherUserId)
            }
            CompletableFuture.runAsync {
                checkAndUpdateChatStatus(event.otherUserId, event.userId)
            }

            logger.debug("Successfully notified WebSocket about relation change: ${event.userId} ${event.action} ${event.otherUserId}")

        } catch (e: Exception) {
            logger.error("Failed to handle follow status change event", e)
        }
    }

    /**
     * 检查两个用户之间的关系，并更新聊天状态
     * - 如果互关 → MUTUAL
     * - 如果单向关注 → 保持PENDING状态（不修改）
     * - 如果取消关注（不是互关）→ 根据消息数量决定：多次聊天→CONFIRMED，1条消息→PENDING
     */
    private fun checkAndUpdateChatStatus(userId: Long, otherUserId: Long) {
        try {
            // 检查 otherUserId 是否关注了 userId
            val otherFollowsUser = followService.existsFollow(otherUserId, userId)

            // 检查 userId 是否关注了 otherUserId
            val userFollowsOther = followService.existsFollow(userId, otherUserId)

            // 获取当前的聊天状态和消息数量
            val chatStatus = chatServiceWrapper.getChatStatus(userId, otherUserId)
            val currentStatus = chatStatus?.get("status") as? String ?: "NONE"
            val messageCount = (chatStatus?.get("messageCount") as? Number)?.toInt() ?: 0

            val newStatus: String

            if (otherFollowsUser && userFollowsOther) {
                // 互关情况：设置为MUTUAL
                newStatus = "MUTUAL"
                logger.info("Mutual follow detected between $userId and $otherUserId, setting status to MUTUAL")
            } else if (userFollowsOther || otherFollowsUser) {
                // 单向关注情况：保持当前状态不变（如果是PENDING则保持PENDING）
                // 只有在当前状态不是PENDING时才设置为CONFIRMED
                if (currentStatus == "PENDING") {
                    logger.info("One-way follow detected but current status is PENDING, keeping PENDING for $userId -> $otherUserId")
                    return // 不修改状态
                } else {
                    newStatus = "CONFIRMED"
                    logger.info("One-way follow detected between $userId and $otherUserId, setting status to CONFIRMED")
                }
            } else {
                // 没有关注关系（取消关注）
                // 根据消息数量决定状态：
                // - 如果有多次聊天（messageCount > 1）→ CONFIRMED
                // - 如果只有1条聊天（messageCount <= 1）→ PENDING
                if (messageCount > 1) {
                    newStatus = "CONFIRMED"
                    logger.info("No follow relation between $userId and $otherUserId, messageCount=$messageCount > 1, setting status to CONFIRMED")
                } else {
                    newStatus = "PENDING"
                    logger.info("No follow relation between $userId and $otherUserId, messageCount=$messageCount <= 1, setting status to PENDING")
                }
            }

            if (newStatus != currentStatus) {
                val success = chatServiceWrapper.updateChatStatus(userId, otherUserId, newStatus)
                if (success) {
                    logger.info("Successfully updated chat status from $currentStatus to $newStatus for $userId and $otherUserId, messageCount=$messageCount")
                } else {
                    logger.warn("Failed to update chat status from $currentStatus to $newStatus for $userId and $otherUserId")
                }
            } else {
                logger.debug("Chat status unchanged: $currentStatus for $userId and $otherUserId")
            }
        } catch (e: Exception) {
            logger.error("Failed to check and update chat status", e)
        }
    }
}
