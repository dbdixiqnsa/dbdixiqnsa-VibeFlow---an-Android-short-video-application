package com.tiktok.mall.controller

import com.tiktok.mall.service.OrderService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * 调试接口控制器
 * 用于测试和开发调试
 */
@RestController
@RequestMapping("/api/v1/mall/debug")
class DebugController(private val orderService: OrderService) {

    /**
     * 调试接口：将订单过期时间设置为10秒后（用于测试过期自动处理）
     * POST /api/v1/mall/debug/orders/{orderId}/expire
     */
    @PostMapping("/orders/{orderId}/expire")
    fun debugSetOrderExpire(@PathVariable orderId: Long): ResponseEntity<Any> {
        val result = orderService.debugSetExpireIn10Seconds(orderId)
        return if (result) {
            ResponseEntity.ok(mapOf(
                "success" to true,
                "message" to "订单过期时间已设置为10秒后，请等待定时任务执行"
            ))
        } else {
            ResponseEntity.badRequest().body(mapOf(
                "success" to false,
                "message" to "设置失败，订单可能不存在或状态不是PENDING"
            ))
        }
    }
}
