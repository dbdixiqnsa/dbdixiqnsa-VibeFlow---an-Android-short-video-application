package com.tiktok.interact.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.interact.dto.ShareFriendDto
import com.tiktok.interact.dto.ShareRequest
import com.tiktok.interact.dto.ShareResponse
import com.tiktok.interact.dto.UserBasicInfoDto
import com.tiktok.interact.feign.UserFeignClient
import com.tiktok.interact.service.FollowService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.*
import java.time.LocalDateTime

/**
 * 分享相关接口
 */
@RestController
@RequestMapping("/api/v1/shares")
class ShareController(
    private val followService: FollowService,
    private val userFeignClient: UserFeignClient,
    private val jdbcTemplate: JdbcTemplate
) {
    private val logger = LoggerFactory.getLogger(ShareController::class.java)

    /**
     * 获取可分享好友列表（基于会话表，直接查询数据库）
     * 条件：有聊天会话（chat_sessions is_active=1）且聊天状态为CONFIRMED或MUTUAL
     */
    @GetMapping("/friends/{userId}")
    fun getShareableFriends(@PathVariable userId: Long): ApiResponse<List<ShareFriendDto>> {
        logger.info("Getting shareable friends for user $userId")

        try {
            // 1. 直接从 chat_sessions 表查询与 userId 有会话的用户（is_active=1）
            // 2. 同时检查 chat_status 表，状态必须是 CONFIRMED 或 MUTUAL
            val sql = """
                SELECT DISTINCT
                    CASE
                        WHEN cs.user1_id = ? THEN cs.user2_id
                        ELSE cs.user1_id
                    END as friend_id
                FROM chat_sessions cs
                LEFT JOIN chat_status cst ON (
                    (cst.user_id = ? AND cst.other_user_id = CASE WHEN cs.user1_id = ? THEN cs.user2_id ELSE cs.user1_id END)
                )
                WHERE (cs.user1_id = ? OR cs.user2_id = ?)
                AND cs.is_active = 1
                AND (cst.status = 'CONFIRMED' OR cst.status = 'MUTUAL' OR cst.status IS NULL)
            """.trimIndent()

            val shareableUserIds = jdbcTemplate.queryForList(sql, Long::class.java, userId, userId, userId, userId, userId)
            logger.info("Shareable user IDs from chat_sessions for user $userId: $shareableUserIds")

            if (shareableUserIds.isEmpty()) {
                return ApiResponse.success(emptyList())
            }

            // 3. 直接通过 JDBC 查询用户信息
            val userInfos = getUserBasicInfosFromDb(shareableUserIds)
            logger.info("User infos from DB: $userInfos")

            // 4. 获取用户的关注列表（用于标记关系类型）
            val followingUsers = followService.getFollowingUsers(userId)
            val followerUsers = followService.getFollowerUsers(userId)
            val mutualUsers = followService.getMutualFollowUsers(userId)

            // 5. 构建返回列表，标记关系类型
            val friends = shareableUserIds.mapNotNull { otherUserId ->
                val userInfo = userInfos.find { it.userId == otherUserId }
                if (userInfo != null) {
                    val relationType = when {
                        mutualUsers.contains(otherUserId) -> "mutual"
                        followingUsers.contains(otherUserId) -> "following"
                        followerUsers.contains(otherUserId) -> "follower"
                        else -> "friend"
                    }
                    ShareFriendDto(
                        userId = userInfo.userId,
                        username = userInfo.username,
                        nickname = userInfo.nickname,
                        avatar = userInfo.avatar,
                        relationType = relationType
                    )
                } else {
                    null
                }
            }

            // 6. 排序：互关在前，然后是关注，最后是粉丝
            val sortedFriends = friends.sortedByDescending { it.relationType }

            logger.info("Found ${sortedFriends.size} shareable friends for user $userId")
            return ApiResponse.success(sortedFriends)

        } catch (e: Exception) {
            logger.error("Failed to get shareable friends for user $userId", e)
            return ApiResponse.error(message = "获取好友列表失败", code = 500)
        }
    }

    /**
     * 分享视频给好友
     */
    @PostMapping
    @ResponseStatus(HttpStatus.OK)
    fun shareVideo(@RequestBody request: ShareRequest): ApiResponse<ShareResponse> {
        logger.info("Sharing video ${request.videoId} from user ${request.senderId} to friend ${request.friendUserId}")

        try {
            // 1. 验证分享者
            val senderId = request.senderId

            // 2. 验证好友是否存在且可分享
            val friendUserId = request.friendUserId
            if (friendUserId == null || friendUserId <= 0) {
                return ApiResponse.error(message = "无效的好友ID", code = 400)
            }

            // 3. 检查黑名单关系（直接从数据库查询）
            val isBlockedByFriend = isUserBlocked(friendUserId, senderId)
            if (isBlockedByFriend) {
                return ApiResponse.error(message = "您已被对方拉黑", code = 403)
            }

            // 4. 验证视频是否存在且已完成处理
            val videoExists = checkVideoExists(request.videoId)
            logger.info("Video exists check: videoId=${request.videoId}, exists=$videoExists")
            if (!videoExists) {
                return ApiResponse.error(message = "视频不存在", code = 404)
            }

            // 5. 保存视频分享消息到messages表（直接操作数据库）
            logger.info("Saving video share message to messages table")
            saveVideoShareMessage(
                senderId = senderId,
                receiverId = friendUserId,
                videoId = request.videoId,
                message = request.message ?: "分享了一个视频"
            )

            // 6. 保存分享记录到shares表
            logger.info("Saving share record to shares table")
            val shareId = saveShareRecord(
                userId = senderId,
                videoId = request.videoId,
                shareType = request.shareType ?: 1,
                friendUserId = friendUserId,
                message = request.message
            )

            // 7. 更新视频的分享数量
            val newShareCount = incrementVideoShareCount(request.videoId)

            // 8. 记录分享行为到video_behaviors表
            recordShareBehavior(senderId, request.videoId, request.shareType ?: 1)

            logger.info("Video shared successfully: shareId=$shareId, videoId=${request.videoId}, from=$senderId to=$friendUserId, newShareCount=$newShareCount")

            return ApiResponse.success(ShareResponse(
                shareId = shareId,
                videoId = request.videoId,
                friendUserId = friendUserId,
                message = "分享成功",
                shareCount = newShareCount
            ))

        } catch (e: Exception) {
            logger.error("Failed to share video: videoId=${request.videoId}, senderId=${request.senderId}, friendUserId=${request.friendUserId}", e)
            return ApiResponse.error(message = "分享失败: ${e.message}", code = 500)
        }
    }

    /**
     * 批量获取用户基本信息（从数据库直接查询）
     */
    private fun getUserBasicInfosFromDb(userIds: List<Long>): List<UserBasicInfoDto> {
        if (userIds.isEmpty()) return emptyList()

        try {
            val placeholders = userIds.joinToString(",") { "?" }
            val sql = """
                SELECT id, username, nickname, avatar
                FROM users
                WHERE id IN ($placeholders)
            """.trimIndent()

            return jdbcTemplate.query(sql, userIds.toTypedArray()) { rs, _ ->
                UserBasicInfoDto(
                    userId = rs.getLong("id"),
                    username = rs.getString("username") ?: "",
                    nickname = rs.getString("nickname"),
                    avatar = rs.getString("avatar")
                )
            }
        } catch (e: Exception) {
            logger.error("Failed to get user infos from DB", e)
            return emptyList()
        }
    }

    /**
     * 批量获取用户基本信息（通过Feign调用）
     */
    private fun getUserBasicInfos(userIds: List<Long>): List<UserBasicInfoDto> {
        if (userIds.isEmpty()) return emptyList()
        
        try {
            // 调用 user-service 获取用户信息
            val response = userFeignClient.getUsersBatch(userIds.joinToString(","))
            @Suppress("UNCHECKED_CAST")
            val userList = response?.data as? List<Map<String, Any>>
            if (response?.code == 200 && userList != null) {
                return userList.mapNotNull { user ->
                    try {
                        UserBasicInfoDto(
                            userId = (user["id"] as? Number)?.toLong() ?: 0L,
                            username = user["username"] as? String ?: "",
                            nickname = user["nickname"] as? String,
                            avatar = user["avatar"] as? String
                        )
                    } catch (e: Exception) {
                        logger.warn("Failed to parse user info: $user", e)
                        null
                    }
                }
            }
        } catch (e: Exception) {
            logger.warn("Failed to get user batch info", e)
        }
        
        return emptyList()
    }

    /**
     * 检查视频是否存在且已完成处理
     */
    private fun checkVideoExists(videoId: Long): Boolean {
        // status: 0-上传中, 1-处理中, 2-已完成, 3-处理失败, 4-已删除
        // 只允许分享已完成(status=2)且未删除(status!=4)的视频
        val sql = "SELECT COUNT(*) FROM videos WHERE id = ? AND status = 2"
        val count = jdbcTemplate.queryForObject(sql, Int::class.java, videoId) ?: 0
        return count > 0
    }

    /**
     * 保存分享记录
     */
    private fun saveShareRecord(
        userId: Long,
        videoId: Long,
        shareType: Int,
        friendUserId: Long?,
        message: String?
    ): Long {
        val sql = """
            INSERT INTO shares (user_id, video_id, share_type, friend_user_id, message, created_at)
            VALUES (?, ?, ?, ?, ?, ?)
        """.trimIndent()

        val now = LocalDateTime.now()

        jdbcTemplate.update(sql, userId, videoId, shareType, friendUserId, message, now)
        
        // 获取生成的ID
        val idSql = "SELECT LAST_INSERT_ID()"
        return jdbcTemplate.queryForObject(idSql, Long::class.java) ?: 0L
    }

    /**
     * 增加视频分享数量，返回更新后的分享数
     */
    private fun incrementVideoShareCount(videoId: Long): Long {
        // 先获取更新前的数量
        val beforeSql = "SELECT share_count FROM videos WHERE id = ?"
        val beforeCount = jdbcTemplate.queryForObject(beforeSql, Long::class.java, videoId) ?: 0L
        
        // 更新数量
        val sql = "UPDATE videos SET share_count = share_count + 1 WHERE id = ?"
        jdbcTemplate.update(sql, videoId)
        
        // 返回更新后的数量
        return beforeCount + 1
    }

    /**
     * 检查用户是否被拉黑（直接查询数据库）
     * @return true 表示 userId 被 otherUserId 拉黑
     */
    private fun isUserBlocked(userId: Long, otherUserId: Long): Boolean {
        val sql = "SELECT COUNT(*) FROM blacklist WHERE user_id = ? AND blocked_user_id = ?"
        val count = jdbcTemplate.queryForObject(sql, Int::class.java, otherUserId, userId) ?: 0
        return count > 0
    }

    /**
     * 保存视频分享消息到messages表（直接操作数据库）
     */
    private fun saveVideoShareMessage(
        senderId: Long,
        receiverId: Long,
        videoId: Long,
        message: String
    ) {
        // 获取视频信息（包括点赞数和时长）
        val videoInfo = getVideoInfo(videoId)
        val videoTitle = videoInfo?.get("title") as? String ?: "分享视频"
        val videoCover = videoInfo?.get("cover") as? String
        val videoUrl = videoInfo?.get("video_url") as? String
        val videoDuration = videoInfo?.get("duration") as? Int ?: 0

        // 获取视频点赞数
        val likeCount = getVideoLikeCount(videoId)

        // 构建消息内容JSON
        val content = """{"videoId":$videoId,"message":"$message","videoTitle":"$videoTitle","videoCover":"${videoCover ?: ""}","videoUrl":"${videoUrl ?: ""}","likeCount":$likeCount,"duration":$videoDuration}"""

        logger.info("Saving video share message to database: senderId=$senderId, receiverId=$receiverId, videoId=$videoId, content=$content")

        // 保存消息到messages表
        val messageSql = """
            INSERT INTO messages (sender_id, receiver_id, content, message_type, video_id, created_at)
            VALUES (?, ?, ?, 3, ?, ?)
        """.trimIndent()

        val now = LocalDateTime.now()
        jdbcTemplate.update(messageSql, senderId, receiverId, content, videoId, now)

        // 更新或创建聊天会话
        updateChatSession(senderId, receiverId, "分享视频: $videoTitle")

        logger.info("Video share message saved to database: from=$senderId to=$receiverId videoId=$videoId")
    }

    /**
     * 获取视频信息
     */
    private fun getVideoInfo(videoId: Long): Map<String, Any>? {
        // status: 0-上传中, 1-处理中, 2-已完成, 3-处理失败, 4-已删除
        // 查询已完成的视频
        val sql = "SELECT id, title, cover, video_url, duration FROM videos WHERE id = ? AND status = 2"
        return try {
            jdbcTemplate.queryForMap(sql, videoId)
        } catch (e: Exception) {
            logger.warn("Failed to get video info for videoId: $videoId", e)
            null
        }
    }

    /**
     * 获取视频点赞数
     */
    private fun getVideoLikeCount(videoId: Long): Int {
        val sql = "SELECT COUNT(*) FROM likes WHERE video_id = ?"
        return try {
            jdbcTemplate.queryForObject(sql, Int::class.java, videoId) ?: 0
        } catch (e: Exception) {
            logger.warn("Failed to get like count for videoId: $videoId", e)
            0
        }
    }

    /**
     * 更新或创建聊天会话
     */
    private fun updateChatSession(user1Id: Long, user2Id: Long, lastMessage: String) {
        val user1 = minOf(user1Id, user2Id)
        val user2 = maxOf(user1Id, user2Id)
        val now = LocalDateTime.now()

        // 检查会话是否存在
        val checkSql = "SELECT id FROM chat_sessions WHERE user1_id = ? AND user2_id = ?"
        val exists = jdbcTemplate.queryForList(checkSql, Long::class.java, user1, user2).isNotEmpty()

        if (exists) {
            // 更新会话
            val updateSql = """
                UPDATE chat_sessions
                SET last_message_content = ?, last_message_time = ?,
                    unread_count_user1 = unread_count_user1 + CASE WHEN ? = user1_id THEN 1 ELSE 0 END,
                    unread_count_user2 = unread_count_user2 + CASE WHEN ? = user2_id THEN 1 ELSE 0 END
                WHERE user1_id = ? AND user2_id = ?
            """.trimIndent()
            jdbcTemplate.update(updateSql, lastMessage, now, user1Id, user1Id, user1, user2)
        } else {
            // 创建新会话
            val insertSql = """
                INSERT INTO chat_sessions (user1_id, user2_id, last_message_content, last_message_time,
                    unread_count_user1, unread_count_user2, is_active, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?)
            """.trimIndent()

            val unread1 = if (user1Id == user1) 1 else 0
            val unread2 = if (user1Id == user2) 1 else 0

            jdbcTemplate.update(insertSql, user1, user2, lastMessage, now, unread1, unread2, now)
        }
    }
    
    /**
     * 记录分享行为到video_behaviors表
     * behavior_type = 4 表示分享
     */
    private fun recordShareBehavior(userId: Long, videoId: Long, shareType: Int) {
        try {
            val sql = """
                INSERT INTO video_behaviors (user_id, video_id, behavior_type, source, created_at)
                VALUES (?, ?, 4, ?, ?)
            """.trimIndent()
            
            val now = LocalDateTime.now()
            val source = when (shareType) {
                1 -> "friend"
                2 -> "link"
                3 -> "platform"
                else -> "friend"
            }
            
            jdbcTemplate.update(sql, userId, videoId, source, now)
            logger.info("Share behavior recorded: userId=$userId, videoId=$videoId, shareType=$shareType")
        } catch (e: Exception) {
            logger.error("Failed to record share behavior", e)
        }
    }
}
