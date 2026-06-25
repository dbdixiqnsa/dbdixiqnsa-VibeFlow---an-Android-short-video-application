package com.tiktok.user.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.user.service.IUserService
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

/**
 * 内部用户相关接口
 * - 提供给其他微服务用于鉴权 / 更新计数等受限操作
 */
@RestController
@RequestMapping("/internal")
class InternalUserController(
    private val userService: IUserService
) {
    private val logger = LoggerFactory.getLogger(InternalUserController::class.java)

    /**
     * 从 Authorization: Bearer {token} 中解析并返回 userId
     */
    @GetMapping("/auth/user-id")
    fun getUserId(@RequestHeader("Authorization", required = false) authorization: String?): ApiResponse<Long> {
        if (authorization.isNullOrBlank() || !authorization.startsWith("Bearer ")) {
            return ApiResponse.error(message = "missing or invalid authorization", code = 401)
        }
        val token = authorization.substringAfter("Bearer ").trim()

        return try {
            val userId = userService.getUserIdFromToken(token)
            logger.debug("Resolved userId from token: $userId")
            ApiResponse.success(userId)
        } catch (e: Exception) {
            logger.error("Failed to extract userId from token: ${e.message}", e)
            ApiResponse.error(message = "invalid token", code = 401)
        }
    }

    /**
     * 增加用户的关注数（internal）
     */
    @PostMapping("/users/{userId}/follow-count/increment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun incrementFollowCount(@PathVariable userId: Long, @RequestHeader("X-Event-Id", required = false) eventId: String?) {
        userService.incrementFollowCount(userId, eventId)
    }

    /**
     * 增加用户的粉丝数（internal）
     */
    @PostMapping("/users/{userId}/follower-count/increment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun incrementFollowerCount(@PathVariable userId: Long, @RequestHeader("X-Event-Id", required = false) eventId: String?) {
        userService.incrementFollowerCount(userId, eventId)
    }

    /**
     * 减少用户的关注数（internal）
     */
    @PostMapping("/users/{userId}/follow-count/decrement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun decrementFollowCount(@PathVariable userId: Long, @RequestHeader("X-Event-Id", required = false) eventId: String?) {
        userService.decrementFollowCount(userId, eventId)
    }

    /**
     * 减少用户的粉丝数（internal）
     */
    @PostMapping("/users/{userId}/follower-count/decrement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun decrementFollowerCount(@PathVariable userId: Long, @RequestHeader("X-Event-Id", required = false) eventId: String?) {
        userService.decrementFollowerCount(userId, eventId)
    }

    /**
     * 获取用户基本信息（internal）
     */
    @GetMapping("/users/{userId}/info")
    fun getUserInfo(@PathVariable userId: Long): ApiResponse<com.tiktok.user.dto.UserInfoResponse> {
        return try {
            val userInfo = userService.getUserInfoById(userId, null)
            ApiResponse.success(userInfo)
        } catch (e: Exception) {
            logger.error("Failed to get user info for userId: $userId", e)
            ApiResponse.error<com.tiktok.user.dto.UserInfoResponse>(500, "获取用户信息失败")
        }
    }

    /**
     * 批量获取用户基本信息（internal）
     */
    @GetMapping("/users/batch")
    fun getUsersBatch(@RequestParam("userIds") userIds: String): ApiResponse<List<com.tiktok.user.dto.UserInfoResponse>> {
        return try {
            val userIdList = userIds.split(",").mapNotNull { it.trim().toLongOrNull() }
            if (userIdList.isEmpty()) {
                return ApiResponse.success(emptyList())
            }

            val userInfos = userIdList.mapNotNull { userId ->
                try {
                    userService.getUserInfoById(userId, null)
                } catch (e: Exception) {
                    logger.warn("Failed to get user info for userId: $userId", e)
                    null
                }
            }
            ApiResponse.success(userInfos)
        } catch (e: Exception) {
            logger.error("Failed to get batch user info for userIds: $userIds", e)
            ApiResponse.error< List<com.tiktok.user.dto.UserInfoResponse>>(500, "批量获取用户信息失败")
        }
    }
}

