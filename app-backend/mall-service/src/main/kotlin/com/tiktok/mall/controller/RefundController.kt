package com.tiktok.mall.controller

import com.tiktok.mall.service.OrderService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/**
 * 退款相关 API 控制器
 * 基础路径: /api/v1/mall/refunds
 */
@RestController
@RequestMapping("/api/v1/mall/refunds")
class RefundController {

    @Autowired
    private lateinit var orderService: OrderService

    /**
     * 获取退款申请详情（包含商品明细）
     * GET /api/v1/mall/refunds/{refundId}
     */
    @GetMapping("/{refundId}")
    fun getRefundDetail(@PathVariable refundId: Long): ResponseEntity<Any> {
        return try {
            val refund = orderService.getRefundRequestById(refundId)
            if (refund == null) {
                ResponseEntity.notFound().build()
            } else {
                ResponseEntity.ok(refund)
            }
        } catch (e: Exception) {
            ResponseEntity.badRequest().body(mapOf("error" to e.message))
        }
    }

    /**
     * 获取退款截止时间信息（用于前端倒计时显示）
     * GET /api/v1/mall/refunds/{refundId}/deadline
     */
    @GetMapping("/{refundId}/deadline")
    fun getRefundDeadline(@PathVariable refundId: Long): ResponseEntity<Any> {
        val refundMap = orderService.getRefundRequestById(refundId)
        if (refundMap == null) {
            return ResponseEntity.notFound().build()
        }

        // 从Map中获取数据
        val deadlineStr = refundMap["deadline"] as? String
        val deadlineInstant = deadlineStr?.let {
            try {
                // 解析为 Instant（UTC 时间）
                java.time.Instant.parse(it + "Z")
            } catch (_: Exception) {
                null
            }
        }
        val status = refundMap["status"] as? String ?: ""

        // 使用 UTC 时间进行比较
        val nowInstant = java.time.Instant.now()
        val isExpired = deadlineInstant?.isBefore(nowInstant) == true
        val remainingSeconds = if (deadlineInstant != null && !isExpired) {
            java.time.Duration.between(nowInstant, deadlineInstant).seconds
        } else {
            0L
        }

        val autoApprovedValue = (refundMap["autoApproved"] as? Number)?.toInt() ?: 0
        val isAutoApproved = autoApprovedValue == 1

        return ResponseEntity.ok(mapOf(
            "refundId" to refundId,
            "status" to status,
            "deadline" to (deadlineStr ?: ""),
            "isExpired" to isExpired,
            "remainingSeconds" to remainingSeconds,
            "autoApproved" to isAutoApproved,
            "isFullRefund" to ((refundMap["refundScope"] as? String) == "FULL")
        ))
    }

    /**
     * 触发退款自动批准检查（前端倒计时结束后调用）
     * POST /api/v1/mall/refunds/{refundId}/check-auto-approve
     */
    @PostMapping("/{refundId}/check-auto-approve")
    fun checkAutoApprove(@PathVariable refundId: Long): ResponseEntity<Any> {
        return try {
            val result = orderService.checkAndExecuteAutoApprove(refundId)
            if (result["success"] == true) {
                ResponseEntity.ok(result)
            } else {
                ResponseEntity.badRequest().body(result)
            }
        } catch (e: Exception) {
            ResponseEntity.badRequest().body(mapOf(
                "success" to false,
                "message" to "操作失败：${e.message}"
            ))
        }
    }

    /**
     * 取消退款申请
     * POST /api/v1/mall/refunds/{refundId}/cancel
     */
    @PostMapping("/{refundId}/cancel")
    fun cancelRefund(@PathVariable refundId: Long): ResponseEntity<Any> {
        return try {
            val result = orderService.cancelRefundRequest(refundId)
            if (result["success"] == true) {
                ResponseEntity.ok(result)
            } else {
                ResponseEntity.badRequest().body(result)
            }
        } catch (e: Exception) {
            ResponseEntity.badRequest().body(mapOf(
                "success" to false,
                "message" to "取消失败：${e.message}"
            ))
        }
    }
}
