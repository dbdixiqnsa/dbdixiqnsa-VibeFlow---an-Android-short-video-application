package com.tiktok.interact.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.interact.dto.MessagePageResponse
import com.tiktok.interact.dto.MessageThreadDto
import com.tiktok.interact.dto.UserInfoDto
import com.tiktok.interact.service.FollowService
import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.*
import org.springframework.cloud.openfeign.FeignClient
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import feign.FeignException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 用户关系查询接口
 * 提供关注、粉丝、互关等用户关系数据查询
 * 注意：聊天功能已迁移到chat-service
 */
@RestController
@RequestMapping("/api/v1/message-page")
class MessagePageController(
    private val followService: FollowService,
    private val userFeignClient: com.tiktok.interact.feign.UserFeignClient,
    private val chatServiceWrapper: com.tiktok.interact.feign.ChatServiceWrapper
) {
    private val logger = LoggerFactory.getLogger(MessagePageController::class.java)

    // 线程池用于并行获取用户信息，避免串行请求导致的性能问题
    private val userInfoExecutor: ExecutorService = Executors.newFixedThreadPool(8)

    /**
     * 获取消息页面的用户关系数据
     * 注意：聊天对话数据现在从chat-service获取
     */
    @GetMapping("/data/{userId}")
    fun getMessagePageData(
        @PathVariable userId: Long,
        @RequestParam(defaultValue = "15") limit: Int
    ): ApiResponse<Any> {
        logger.info("getMessagePageData called for userId=$userId, limit=$limit")

        try {
            // 获取用户关系数据
            val relatedUsers = followService.getAllRelatedUsers(userId)
            logger.debug("Found related users: following=${relatedUsers["following"]?.size ?: 0}, followers=${relatedUsers["followers"]?.size ?: 0}, mutual=${relatedUsers["mutual"]?.size ?: 0}")

            // 合并所有相关的用户ID（关注+粉丝+互关）
            val allRelatedUsersSet = mutableSetOf<Long>()
            relatedUsers.values.forEach { userIds ->
                allRelatedUsersSet.addAll(userIds)
            }

            // 获取需要显示的用户ID：合并关注、互关、以及存在聊天会话的用户
            val followingUsers = relatedUsers["following"] ?: emptyList()
            val mutualUsers = relatedUsers["mutual"] ?: emptyList()

            // 从 chat-service 获取存在聊天记录的用户（无论是发送还是接收消息）
            val chattingUserIds = try {
                chatServiceWrapper.getChattingUserIds(userId)
            } catch (e: feign.FeignException.NotFound) {
                logger.warn("Chat service returned 404 for user $userId - chat service may not be ready yet", e)
                emptyList<Long>()
            } catch (e: feign.FeignException.ServiceUnavailable) {
                logger.warn("Chat service is unavailable for user $userId", e)
                emptyList<Long>()
            } catch (e: Exception) {
                logger.warn("Failed to fetch chatting user IDs for user $userId", e)
                emptyList<Long>()
            }

            // 获取当前用户拉黑的用户列表（需要在获取对话之前）
            val blockedUserIds = try {
                chatServiceWrapper.getBlockedUserIds(userId)
            } catch (e: Exception) {
                logger.warn("Failed to get blocked user IDs for user $userId", e.message)
                emptySet<Long>()
            }
            if (logger.isDebugEnabled) {
                logger.debug("Blocked user IDs for user $userId: $blockedUserIds")
            }

            // 获取聊天相关的最新消息数据
            val messageThreads = try {
                // 从chat-service获取用户的所有对话线程
                val conversationData = chatServiceWrapper.getUserConversations(userId, limit)

                // 获取所有对话用户的ID，用于批量获取聊天状态
                val otherUserIds = conversationData.mapNotNull { conversation ->
                    (conversation["otherUserId"] as? Number)?.toLong()
                }.distinct()

                // 批量获取聊天状态
                val chatStatuses = if (otherUserIds.isNotEmpty()) {
                    chatServiceWrapper.getChatStatusesBatch(userId, otherUserIds)
                } else {
                    emptyMap()
                }

                // 批量获取未读消息数量（避免N+1查询问题）
                val unreadCounts = if (otherUserIds.isNotEmpty()) {
                    chatServiceWrapper.getUnreadCountBatch(userId, otherUserIds)
                } else {
                    emptyMap()
                }

                conversationData.mapNotNull { conversation ->
                    try {
                        val otherUserId = (conversation["otherUserId"] as? Number)?.toLong() ?: return@mapNotNull null

                        // 检查对方用户是否被当前用户拉黑，如果是则不显示该对话
                        if (blockedUserIds.contains(otherUserId)) {
                            logger.info("Skipping conversation with blocked user $otherUserId for user $userId")
                            return@mapNotNull null
                        }

                        val content = conversation["content"] as? String ?: ""
                        val createdAt = conversation["createdAt"] as? String ?: ""
                        val senderId = (conversation["senderId"] as? Number)?.toLong() ?: 0L

                        // 使用批量获取的未读数量
                        val unreadCount = unreadCounts[otherUserId] ?: 0

                        // 获取聊天状态（ChatController已处理业务逻辑）
                        val chatStatusData = chatStatuses[otherUserId]
                        val chatStatus = chatStatusData?.get("status") as? String ?: "CONFIRMED"
                        val isRejectInitiator = chatStatusData?.get("isRejectInitiator") as? Boolean ?: false
                        val isBlockInitiator = chatStatusData?.get("isBlockInitiator") as? Boolean ?: false

                        if (logger.isDebugEnabled) {
                            logger.debug("Parsed conversation: threadId=${conversation["id"]}, otherUserId=$otherUserId, senderId=$senderId, currentUser=$userId, content=$content, unreadCount=$unreadCount, chatStatus=$chatStatus, isRejectInitiator=$isRejectInitiator, isBlockInitiator=$isBlockInitiator")
                        }

                        MessageThreadDto(
                            threadId = (conversation["id"] as? Number)?.toLong() ?: otherUserId,
                            userId = otherUserId,
                            lastMessage = content,
                            timestamp = createdAt,
                            unreadCount = unreadCount,
                            isMuted = false,
                            chatStatus = chatStatus,
                            isRejectInitiator = isRejectInitiator,
                            isBlockInitiator = isBlockInitiator
                        )
                    } catch (e: Exception) {
                        logger.warn("Failed to parse conversation data: $conversation", e)
                        null
                    }
                }
            } catch (e: Exception) {
                logger.warn("Failed to fetch conversation data for user $userId", e)
                emptyList<MessageThreadDto>()
            }

            logger.debug("Final messageThreads: ${messageThreads.map { "threadId=${it.threadId}, userId=${it.userId}" }}")

            // 获取已经在对话线程中的用户ID（这些用户不需要在filteredRelatedUserIds中再次出现）
            val conversationUserIds = messageThreads.map { it.userId }.toSet()

            // 合并且去重：优先显示互关用户和有聊天记录的用户，再显示关注用户
            // 但排除已经在对话线程中的用户和被拉黑的用户（避免重复显示）
            val usersToShowSet = LinkedHashSet<Long>()
            // 1. 互关用户（排除已经在对话中的和被拉黑的）
            mutualUsers.filter { it !in conversationUserIds && it !in blockedUserIds }.forEach { usersToShowSet.add(it) }
            // 2. 有聊天记录的用户（无论是否互关，排除已经在对话中的和被拉黑的）
            chattingUserIds.filter { it !in conversationUserIds && it !in blockedUserIds }.forEach { usersToShowSet.add(it) }
            // 3. 关注用户（补充，排除已经在对话中的和被拉黑的）
            followingUsers.filter { it !in conversationUserIds && it !in blockedUserIds }.forEach { usersToShowSet.add(it) }

            val usersToShow = usersToShowSet.toList()

            logger.debug("Users to show: mutual=${mutualUsers.size}, chatting=${chattingUserIds.size}, following=${followingUsers.size}")
            logger.debug("Conversation user IDs: $conversationUserIds")
            logger.debug("Users to show set (excluding conversation users and blocked users): $usersToShow")

            // 按关注时间或其他逻辑排序（这里简化处理）
            val sortedUserIds = usersToShow.take(limit - conversationUserIds.size)
            logger.debug("Sorted user IDs: $sortedUserIds")

            // 获取所有需要显示用户信息的所有用户ID（包括对话用户和相关用户）
            // 确保filteredRelatedUserIds包含所有应该显示头像的用户
            val allConversationUserIds = messageThreads.map { it.userId }.toSet()
            val allUsersForStories = sortedUserIds + allConversationUserIds
            val allUserIds = allUsersForStories.toSet()

            logger.debug("Conversation user IDs: $allConversationUserIds")
            logger.debug("Sorted user IDs for stories: $sortedUserIds")
            logger.debug("All users for stories: $allUsersForStories")

            val userInfos = mutableMapOf<Long, UserInfoDto>()

            try {
                // 并行批量获取用户信息（优化性能）
                logger.info("Fetching user infos for IDs (parallel): $allUserIds")

                val userIdList = allUserIds.toList()
                if (userIdList.isNotEmpty()) {
                    // 创建并行任务
                    val futures = userIdList.map { uid ->
                        CompletableFuture.runAsync({
                            try {
                                val userResponse = userFeignClient.getUserInfo(uid)
                                if (userResponse.code == 200 && userResponse.data != null) {
                                    val userData = userResponse.data!!
                                    val userInfo = UserInfoDto(
                                        userId = (userData["id"] as? Number)?.toLong() ?: uid,
                                        username = userData["username"] as? String ?: "",
                                        nickname = (userData["nickname"] as? String) ?: (userData["username"] as? String) ?: "",
                                        avatar = userData["avatar"] as? String
                                    )
                                    synchronized(userInfos) {
                                        userInfos[uid] = userInfo
                                    }
                                }
                            } catch (e: feign.FeignException.NotFound) {
                                val defaultUserInfo = UserInfoDto(userId = uid, username = "用户$uid", nickname = "用户$uid", avatar = null)
                                synchronized(userInfos) {
                                    userInfos[uid] = defaultUserInfo
                                }
                            } catch (e: Exception) {
                                val defaultUserInfo = UserInfoDto(userId = uid, username = "用户$uid", nickname = "用户$uid", avatar = null)
                                synchronized(userInfos) {
                                    userInfos[uid] = defaultUserInfo
                                }
                            }
                        }, userInfoExecutor)
                    }

                    // 等待所有任务完成，设置超时
                    CompletableFuture.allOf(*futures.toTypedArray()).get(10, java.util.concurrent.TimeUnit.SECONDS)
                }

                logger.info("User info fetching completed. Total users: ${allUserIds.size}, Successful: ${userInfos.size}")
            } catch (e: Exception) {
                logger.error("Failed to fetch user infos", e)
            }

            // filteredRelatedUserIds 应该包含所有应该在顶部显示头像的用户
            // 包括：有聊天记录的用户 + 互关用户 + 关注用户（去重）
            val allRelatedUserIds = (messageThreads.map { it.userId } + sortedUserIds).distinct()

            logger.debug("Final filteredRelatedUserIds: $allRelatedUserIds")

            val response = MessagePageResponse(
                userId = userId,
                relatedUsers = relatedUsers,
                conversations = messageThreads, // 返回消息线程数据
                chattingUserIds = messageThreads.map { it.userId }, // 返回有聊天记录的用户ID
                filteredRelatedUserIds = allRelatedUserIds, // 包含所有应该显示头像的用户
                chatStatuses = emptyList(), // 已移除
                userInfos = userInfos
            )

            logger.debug("Returning message page data: ${sortedUserIds.size} users, ${userInfos.size} user infos")
            return ApiResponse.success(response)
        } catch (e: Exception) {
            logger.error("Failed to get message page data for user $userId", e)
            return ApiResponse.errorResp("获取消息页面数据失败: ${e.message}")
        }
    }

    /**
     * 获取用户关注列表
     */
    @GetMapping("/following/{userId}")
    fun getFollowingUsers(
        @PathVariable userId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int
    ): ApiResponse<Map<String, Any>> {
        logger.info("getFollowingUsers called for userId=$userId, page=$page, pageSize=$pageSize")

        return try {
            val followingUsers = followService.getFollowingUsers(userId)
            // 手动实现分页逻辑
            val startIndex = page * pageSize
            val endIndex = minOf(startIndex + pageSize, followingUsers.size)
            val pageUsers = if (startIndex < followingUsers.size) {
                followingUsers.subList(startIndex, endIndex)
            } else {
                emptyList()
            }

            ApiResponse.success(mapOf(
                "users" to pageUsers,
                "totalCount" to followingUsers.size.toLong(),
                "hasMore" to (endIndex < followingUsers.size),
                "currentPage" to page
            ))
        } catch (e: Exception) {
            logger.error("Failed to get following users for user $userId", e)
            ApiResponse.error<Map<String, Any>>(500, "获取关注列表失败: ${e.message}")
        }
    }

    /**
     * 获取用户粉丝列表
     */
    @GetMapping("/followers/{userId}")
    fun getFollowerUsers(
        @PathVariable userId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int
    ): ApiResponse<Map<String, Any>> {
        logger.info("getFollowerUsers called for userId=$userId, page=$page, pageSize=$pageSize")

        return try {
            val followerUsers = followService.getFollowerUsers(userId)
            // 手动实现分页逻辑
            val startIndex = page * pageSize
            val endIndex = minOf(startIndex + pageSize, followerUsers.size)
            val pageUsers = if (startIndex < followerUsers.size) {
                followerUsers.subList(startIndex, endIndex)
            } else {
                emptyList()
            }

            ApiResponse.success(mapOf(
                "users" to pageUsers,
                "totalCount" to followerUsers.size.toLong(),
                "hasMore" to (endIndex < followerUsers.size),
                "currentPage" to page
            ))
        } catch (e: Exception) {
            logger.error("Failed to get follower users for user $userId", e)
            ApiResponse.error<Map<String, Any>>(500, "获取粉丝列表失败: ${e.message}")
        }
    }

    /**
     * 获取互关用户列表
     */
    @GetMapping("/mutual-follows/{userId}")
    fun getMutualFollowUsers(@PathVariable userId: Long): ApiResponse<List<Long>> {
        logger.info("getMutualFollowUsers called for userId=$userId")

        return try {
            val mutualUsers = followService.getMutualFollowUsers(userId)
            ApiResponse.success(mutualUsers)
        } catch (e: Exception) {
            logger.error("Failed to get mutual follow users for user $userId", e)
            ApiResponse.error<List<Long>>(500, "获取互关用户失败: ${e.message}")
        }
    }

    /**
     * 确认聊天请求
     */
    @PostMapping("/confirm-chat")
    fun confirmChat(
        @RequestParam userId: Long,
        @RequestParam otherUserId: Long
    ): ApiResponse<String> {
        logger.info("Confirm chat request: $userId confirms chat with $otherUserId")

        return try {
            val result = chatServiceWrapper.confirmChat(userId, otherUserId)
            if (result) {
                ApiResponse.success("聊天已确认")
            } else {
                ApiResponse.error(500, "确认聊天失败")
            }
        } catch (e: Exception) {
            logger.error("Failed to confirm chat", e)
            ApiResponse.error(500, "确认聊天失败: ${e.message}")
        }
    }

    /**
     * 拒绝聊天请求
     */
    @PostMapping("/reject-chat")
    fun rejectChat(
        @RequestParam userId: Long,
        @RequestParam otherUserId: Long
    ): ApiResponse<String> {
        logger.info("Reject chat request: $userId rejects chat with $otherUserId")

        return try {
            val result = chatServiceWrapper.rejectChat(userId, otherUserId)
            if (result) {
                ApiResponse.success("聊天已拒绝")
            } else {
                ApiResponse.error(500, "拒绝聊天失败")
            }
        } catch (e: Exception) {
            logger.error("Failed to reject chat", e)
            ApiResponse.error(500, "拒绝聊天失败: ${e.message}")
        }
    }
}