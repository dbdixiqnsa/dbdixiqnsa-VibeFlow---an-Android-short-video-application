package com.tiktok.chat.feign

import com.tiktok.common.model.ApiResponse
import org.springframework.cloud.openfeign.FeignClient
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable

/**
 * 与 user-service 的 Feign 客户端（内部调用）
 */
@FeignClient(name = "user-service")
interface UserFeignClient {
    @GetMapping("/api/v1/internal/users/{userId}/info")
    fun getUserInfo(@PathVariable("userId") userId: Long): ApiResponse<Map<String, Any>>
}

