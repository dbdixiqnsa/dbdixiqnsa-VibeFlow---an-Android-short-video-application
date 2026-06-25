package com.tiktok.interact.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.interact.dto.FollowRequest
import com.tiktok.interact.service.FollowService
import com.tiktok.interact.feign.UserFeignClient
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import org.springframework.beans.factory.annotation.Value

/**
 * 关注相关接口（对外）
 */
@RestController
@RequestMapping("/api/v1/users")
class FollowController(
    private val followService: FollowService,
    private val userFeignClient: UserFeignClient
) {
    @Value("\${internal.api.token:}")
    private lateinit var internalApiToken: String
    private val logger = LoggerFactory.getLogger(FollowController::class.java)

    @PostMapping("/{userId}/follow")
    @ResponseStatus(HttpStatus.OK)
    fun followAction(
        @PathVariable userId: Long,
        @RequestBody request: FollowRequest
    ): ApiResponse<Any> {
        // 从SecurityContext中获取用户ID
        val authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().authentication
        val followerId = authentication.principal as? Long ?: run {
            return ApiResponse.error(message = "unauthenticated", code = 401)
        }

        when (request.action) {
            "follow" -> followService.followUser(followerId, userId)
            "unfollow" -> followService.unfollowUser(followerId, userId)
            else -> return ApiResponse.error(message = "invalid action", code = 400)
        }

        return ApiResponse.success(message = "ok")
    }

    /**
     * 内部接口：检查 followerId 是否关注 followingId
     * 供其他微服务内部调用（无需 Authorization）
     */
    @GetMapping("/internal/follows/exists")
    fun existsFollow(
        @RequestParam followerId: Long,
        @RequestParam followingId: Long,
        @RequestHeader("X-Internal-Token", required = false) token: String?
    ): ApiResponse<Boolean> {
        // 简单的 header token 校验，防止外部滥用。token 在配置中设置 internal.api.token
        if (internalApiToken.isBlank() || token == null || token != internalApiToken) {
            logger.warn("existsFollow access denied for token=${token == null}")
            return ApiResponse.error(message = "forbidden", code = 403)
        }

        val exists = try {
            followService.existsFollow(followerId, followingId)
        } catch (e: Exception) {
            logger.error("existsFollow error for $followerId -> $followingId", e)
            false
        }
        return ApiResponse.success(exists)
    }

    /**
     * 获取用户的关注列表
     */
    @GetMapping("/{userId}/following")
    fun getFollowingUsers(
        @PathVariable userId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int
    ): ApiResponse<List<Long>> {
        val following = followService.getFollowingUsers(userId)
        val startIndex = page * pageSize
        val endIndex = minOf(startIndex + pageSize, following.size)
        val paginatedFollowing = if (startIndex < following.size) {
            following.subList(startIndex, endIndex)
        } else {
            emptyList()
        }
        return ApiResponse.success(paginatedFollowing)
    }

    /**
     * 获取用户的粉丝列表
     */
    @GetMapping("/{userId}/followers")
    fun getFollowerUsers(
        @PathVariable userId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int
    ): ApiResponse<List<Long>> {
        val followers = followService.getFollowerUsers(userId)
        val startIndex = page * pageSize
        val endIndex = minOf(startIndex + pageSize, followers.size)
        val paginatedFollowers = if (startIndex < followers.size) {
            followers.subList(startIndex, endIndex)
        } else {
            emptyList()
        }
        return ApiResponse.success(paginatedFollowers)
    }

    /**
     * 获取用户的互关列表
     */
    @GetMapping("/{userId}/mutual-follows")
    fun getMutualFollowUsers(@PathVariable userId: Long): ApiResponse<List<Long>> {
        val mutual = followService.getMutualFollowUsers(userId)
        return ApiResponse.success(mutual)
    }

    /**
     * 内部接口：获取用户的关注列表ID
     * 供其他微服务内部调用（无需 Authorization）
     */
    @GetMapping("/internal/following/{userId}")
    fun getFollowingUserIdsInternal(
        @PathVariable userId: Long,
        @RequestHeader("X-Internal-Token", required = false) token: String?
    ): ApiResponse<List<Long>> {
        if (internalApiToken.isBlank() || token == null || token != internalApiToken) {
            logger.warn("getFollowingUserIdsInternal access denied for token=${token == null}")
            return ApiResponse.error(message = "forbidden", code = 403)
        }
        val following = followService.getFollowingUsers(userId)
        return ApiResponse.success(following)
    }

    /**
     * 内部接口：获取用户的互关列表ID
     * 供其他微服务内部调用（无需 Authorization）
     */
    @GetMapping("/internal/mutual-follows/{userId}")
    fun getMutualFollowUserIdsInternal(
        @PathVariable userId: Long,
        @RequestHeader("X-Internal-Token", required = false) token: String?
    ): ApiResponse<List<Long>> {
        if (internalApiToken.isBlank() || token == null || token != internalApiToken) {
            logger.warn("getMutualFollowUserIdsInternal access denied for token=${token == null}")
            return ApiResponse.error(message = "forbidden", code = 403)
        }
        val mutual = followService.getMutualFollowUsers(userId)
        return ApiResponse.success(mutual)
    }

    /**
     * 获取用户的所有相关用户（用于消息页面）
     */
    @GetMapping("/{userId}/related-users")
    fun getAllRelatedUsers(@PathVariable userId: Long): ApiResponse<Map<String, List<Long>>> {
        val relatedUsers = followService.getAllRelatedUsers(userId)
        return ApiResponse.success(relatedUsers)
    }
}

