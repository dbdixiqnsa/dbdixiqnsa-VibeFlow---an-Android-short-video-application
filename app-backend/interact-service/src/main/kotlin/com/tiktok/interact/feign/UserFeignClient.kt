package com.tiktok.interact.feign

import com.tiktok.common.model.ApiResponse
import org.springframework.cloud.openfeign.FeignClient
import org.springframework.web.bind.annotation.*

/**
 * 与 user-service 的内部交互 API（Feign）
 */
@FeignClient(name = "user-service")
interface UserFeignClient {

    @GetMapping("/api/v1/internal/auth/user-id")
    fun getUserId(@RequestHeader("Authorization") authorization: String): ApiResponse<Long>

    @PostMapping("/api/v1/internal/users/{userId}/follow-count/increment")
    fun incrementFollowCount(@PathVariable userId: Long, @RequestHeader("X-Event-Id", required = false) eventId: String? = null)

    @PostMapping("/api/v1/internal/users/{userId}/follower-count/increment")
    fun incrementFollowerCount(@PathVariable userId: Long, @RequestHeader("X-Event-Id", required = false) eventId: String? = null)

    @PostMapping("/api/v1/internal/users/{userId}/follow-count/decrement")
    fun decrementFollowCount(@PathVariable userId: Long, @RequestHeader("X-Event-Id", required = false) eventId: String? = null)

    @PostMapping("/api/v1/internal/users/{userId}/follower-count/decrement")
    fun decrementFollowerCount(@PathVariable userId: Long, @RequestHeader("X-Event-Id", required = false) eventId: String? = null)

    @GetMapping("/api/v1/internal/users/{userId}/info")
    fun getUserInfo(@PathVariable userId: Long): ApiResponse<Map<String, Any>>

    /**
     * 批量获取用户信息
     */
    @GetMapping("/api/v1/internal/users/batch")
    fun getUsersBatch(@RequestParam("userIds") userIds: String): ApiResponse<List<Map<String, Any>>>
}

