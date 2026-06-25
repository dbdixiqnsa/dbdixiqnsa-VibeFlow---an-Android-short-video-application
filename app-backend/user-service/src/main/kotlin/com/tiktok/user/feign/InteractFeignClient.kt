package com.tiktok.user.feign

import com.tiktok.common.model.ApiResponse
import org.springframework.cloud.openfeign.FeignClient
import org.springframework.web.bind.annotation.*
import org.springframework.web.bind.annotation.RequestParam

/**
 * 与 interact-service 的内部交互（查询关注关系）
 */
@FeignClient(name = "interact-service")
interface InteractFeignClient {

    @GetMapping("/api/v1/users/internal/follows/exists")
    fun existsFollow(
        @RequestParam("followerId") followerId: Long,
        @RequestParam("followingId") followingId: Long,
        @RequestHeader("X-Internal-Token") token: String
    ): ApiResponse<Boolean>

    @GetMapping("/api/v1/users/internal/following/{userId}")
    fun getFollowingUserIds(
        @PathVariable("userId") userId: Long,
        @RequestHeader("X-Internal-Token") token: String
    ): ApiResponse<List<Long>>

    @GetMapping("/api/v1/users/internal/mutual-follows/{userId}")
    fun getMutualFollowUserIds(
        @PathVariable("userId") userId: Long,
        @RequestHeader("X-Internal-Token") token: String
    ): ApiResponse<List<Long>>
}

