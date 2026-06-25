package com.tiktok.mall.controller

import com.tiktok.mall.entity.RefundRequest
import com.tiktok.mall.service.OrderService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal

data class OrderItemRequest(
    val skuId: Long? = null,
    val productId: Long? = null,
    val quantity: Int,
    val itemType: String  // "SKU" 或 "PRODUCT"
)

data class CreateOrderRequest(
    val userId: Long,
    val shippingAddressId: Long?,
    val paymentMethod: String?,  // 支付方式：ALIPAY, WECHAT
    val fromCart: Boolean = true,
    val items: List<OrderItemRequest>? = null,
    val remark: String? = null,
    val couponId: Long? = null
)

// 退款商品明细请求
data class RefundItemRequest(
    val orderItemId: Long,
    val quantity: Int  // 退款数量
)

// 退款申请请求（支持多商品部分退款）
data class ApplyRefundRequest(
    val userId: Long,
    val reason: String?,
    val amount: BigDecimal? = null,  // 可不传，后端自动计算
    val items: List<RefundItemRequest>? = null,  // 可空，表示整单退款
    val refundScope: String = "PARTIAL"  // FULL=整单退款, PARTIAL=部分退款
)

// 拒绝退款请求
data class RejectRefundRequest(
    val reviewedBy: Long,
    val rejectReason: String
)

/**
 * 订单控制器：创建订单（购物车结算或立即购买）、查询订单
 */
@RestController
@RequestMapping("/api/v1/mall/orders")
class OrderController(private val orderService: OrderService) {

    @PostMapping
    fun createOrder(@RequestBody req: CreateOrderRequest): ResponseEntity<Any> {
        // 将前端请求转换为 OrderService.CreateItem
        val items = req.items?.map { itemReq ->
            val itemType = try {
                OrderService.ItemType.valueOf(itemReq.itemType.uppercase())
            } catch (e: IllegalArgumentException) {
                // 默认使用 SKU 类型
                OrderService.ItemType.SKU
            }
            OrderService.CreateItem(
                skuId = itemReq.skuId,
                productId = itemReq.productId,
                quantity = itemReq.quantity,
                itemType = itemType
            )
        } ?: emptyList()

        val result = if (req.fromCart) {
            // 从购物车结算，传递选中的商品列表和优惠券ID
            orderService.createOrderFromCart(req.userId, items, req.shippingAddressId, req.paymentMethod, req.remark, req.couponId)
        } else {
            // 立即购买
            orderService.createImmediateOrder(req.userId, items, req.shippingAddressId, req.paymentMethod, req.remark, req.couponId)
        }
        return ResponseEntity.ok(mapOf(
            "orderId" to result.orderId,
            "orderNo" to result.orderNo,
            "expireAt" to result.expireAt.toString()
        ))
    }

    /**
     * 获取用户订单列表
     */
    @GetMapping("/user/{userId}")
    fun getUserOrders(
        @PathVariable userId: Long,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int,
        @RequestParam(required = false) status: String?
    ): ResponseEntity<Any> {
        val orders = orderService.getUserOrders(userId, status)
        return ResponseEntity.ok(mapOf(
            "orders" to orders,
            "total" to orders.size,
            "page" to page,
            "pageSize" to pageSize
        ))
    }

    /**
     * 获取订单详情（含计算后的显示状态）
     * 根据退款商品的实际状态计算订单显示状态
     * GET /api/v1/mall/orders/{orderId}/detail
     */
    @GetMapping("/{orderId}/detail")
    fun getOrderDetailWithCalculatedStatus(@PathVariable orderId: Long): ResponseEntity<Any> {
        val result = orderService.getOrderDetailWithCalculatedStatus(orderId)
        return ResponseEntity.ok(result)
    }

    /**
     * 获取订单详情
     */
    @GetMapping("/{orderId}")
    fun getOrderDetail(@PathVariable orderId: Long): ResponseEntity<Any> {
        val result = orderService.getOrderDetail(orderId)
        return ResponseEntity.ok(result)
    }

    /**
     * 取消订单
     */
    @PostMapping("/{orderId}/cancel")
    fun cancelOrder(@PathVariable orderId: Long): ResponseEntity<Any> {
        orderService.cancelOrder(orderId)
        return ResponseEntity.ok(mapOf("success" to true))
    }

    /**
     * 确认支付成功（将冻结的优惠券标记为已使用）
     * POST /api/v1/mall/orders/{orderId}/confirm-payment
     */
    @PostMapping("/{orderId}/confirm-payment")
    fun confirmPayment(@PathVariable orderId: Long): ResponseEntity<Any> {
        val updated = orderService.confirmPayment(orderId)
        return ResponseEntity.ok(mapOf(
            "success" to true,
            "couponConfirmed" to updated
        ))
    }

    /**
     * 确认收货
     */
    @PostMapping("/{orderId}/confirm")
    fun confirmReceive(@PathVariable orderId: Long): ResponseEntity<Any> {
        orderService.confirmReceive(orderId)
        return ResponseEntity.ok(mapOf("success" to true))
    }

    /**
     * 单个商品确认收货
     * POST /api/v1/mall/orders/{orderId}/items/{itemId}/confirm
     */
    @PostMapping("/{orderId}/items/{itemId}/confirm")
    fun confirmReceiveItem(
        @PathVariable orderId: Long,
        @PathVariable itemId: Long
    ): ResponseEntity<Any> {
        orderService.confirmReceiveItem(orderId, itemId)
        return ResponseEntity.ok(mapOf("success" to true))
    }

    /**
     * 更新订单状态（过期或自定义状态）
     */
    @PostMapping("/{orderId}/status")
    fun updateOrderStatus(
        @PathVariable orderId: Long,
        @RequestParam status: String
    ): ResponseEntity<Any> {
        orderService.updateOrderStatus(orderId, status)
        return ResponseEntity.ok(mapOf("success" to true))
    }

    /**
     * 订单过期处理（同时更新订单状态并恢复优惠券）
     * POST /api/v1/mall/orders/{orderId}/expire
     */
    @PostMapping("/{orderId}/expire")
    fun expireOrder(@PathVariable orderId: Long): ResponseEntity<Any> {
        val restoredCount = orderService.expireOrder(orderId)
        return ResponseEntity.ok(mapOf(
            "success" to true,
            "orderId" to orderId,
            "couponRestored" to restoredCount
        ))
    }

    /**
     * 恢复订单使用的优惠券（不改变订单状态）
     * POST /api/v1/mall/orders/{orderId}/restore-coupon
     */
    @PostMapping("/{orderId}/restore-coupon")
    fun restoreCoupon(@PathVariable orderId: Long): ResponseEntity<Any> {
        val restoredCount = orderService.restoreCoupon(orderId)
        return ResponseEntity.ok(mapOf(
            "success" to true,
            "orderId" to orderId,
            "couponRestored" to restoredCount
        ))
    }

    // ==================== 退款相关接口 ====================

    /**
     * 用户申请退款（支持多商品部分退款）
     * POST /api/v1/mall/orders/{orderId}/refund
     */
    @PostMapping("/{orderId}/refund")
    fun applyRefund(
        @PathVariable orderId: Long,
        @RequestBody req: ApplyRefundRequest
    ): ResponseEntity<Any> {
        // 转换请求中的 items
        val refundItems = req.items?.map { itemReq ->
            OrderService.RefundItemRequest(
                orderItemId = itemReq.orderItemId,
                quantity = itemReq.quantity
            )
        }

        val refundRequest = orderService.applyRefund(
            orderId = orderId,
            userId = req.userId,
            reason = req.reason,
            amount = req.amount,
            refundScope = if (refundItems.isNullOrEmpty()) com.tiktok.mall.entity.RefundScope.FULL else com.tiktok.mall.entity.RefundScope.PARTIAL,
            items = refundItems
        )
        return ResponseEntity.ok(mapOf(
            "success" to true,
            "refundId" to refundRequest.id,
            "orderId" to refundRequest.orderId,
            "amount" to refundRequest.amount.toString(),
            "refundScope" to refundRequest.refundScope,
            "status" to refundRequest.status,
            "message" to "退款申请已提交，等待商家审批"
        ))
    }

    /**
     * 查询订单的退款状态
     * GET /api/v1/mall/orders/{orderId}/refund
     */
    @GetMapping("/{orderId}/refund")
    fun getRefundStatus(
        @PathVariable orderId: Long
    ): ResponseEntity<Any> {
        val refundRequest = orderService.getRefundRequestByOrderId(orderId)
        if (refundRequest == null) {
            return ResponseEntity.ok(mapOf(
                "hasRefundRequest" to false,
                "message" to "该订单暂无退款申请"
            ))
        }
        return ResponseEntity.ok(mapOf(
            "hasRefundRequest" to true,
            "refundRequest" to refundRequest
        ))
    }

    /**
     * 用户查询自己的退款列表
     * GET /api/v1/mall/orders/user/{userId}/refunds
     */
    @GetMapping("/user/{userId}/refunds")
    fun getUserRefundRequests(
        @PathVariable userId: Long
    ): ResponseEntity<Any> {
        val refundRequests = orderService.getUserRefundRequests(userId)
        return ResponseEntity.ok(mapOf(
            "refundRequests" to refundRequests,
            "total" to refundRequests.size
        ))
    }

    /**
     * 获取退款申请详情
     * GET /api/v1/mall/refunds/{refundId}
     */
    @GetMapping("/refunds/{refundId}")
    fun getRefundRequest(
        @PathVariable refundId: Long
    ): ResponseEntity<Any> {
        val refundRequest = orderService.getRefundRequestById(refundId)
        if (refundRequest == null) {
            return ResponseEntity.notFound().build()
        }
        return ResponseEntity.ok(mapOf(
            "refundRequest" to refundRequest
        ))
    }

    /**
     * 获取订单的历史退款记录（分页）
     * GET /api/v1/mall/orders/{orderId}/refund-history
     * @param orderId 订单ID
     * @param excludeRefundId 要排除的退款申请ID
     * @param page 页码（从1开始）
     * @param pageSize 每页数量，默认5
     */
    @GetMapping("/{orderId}/refund-history")
    fun getOrderRefundHistory(
        @PathVariable orderId: Long,
        @RequestParam excludeRefundId: Long,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "5") pageSize: Int
    ): ResponseEntity<Any> {
        val result = orderService.getOrderRefundHistory(orderId, excludeRefundId, page, pageSize)
        return ResponseEntity.ok(result)
    }

    /**
     * 商家同意退款
     * POST /api/v1/mall/admin/refunds/{refundId}/approve
     */
    @PostMapping("/admin/refunds/{refundId}/approve")
    fun approveRefund(
        @PathVariable refundId: Long,
        @RequestParam reviewedBy: Long
    ): ResponseEntity<Any> {
        val refundRequest = orderService.approveRefund(refundId, reviewedBy)
        return ResponseEntity.ok(mapOf(
            "success" to true,
            "refundId" to refundRequest.id,
            "status" to refundRequest.status,
            "message" to "退款已同意，订单状态已更新为已退款"
        ))
    }

    /**
     * 商家拒绝退款
     * POST /api/v1/mall/admin/refunds/{refundId}/reject
     */
    @PostMapping("/admin/refunds/{refundId}/reject")
    fun rejectRefund(
        @PathVariable refundId: Long,
        @RequestBody req: RejectRefundRequest
    ): ResponseEntity<Any> {
        val refundRequest = orderService.rejectRefund(refundId, req.reviewedBy, req.rejectReason)
        return ResponseEntity.ok(mapOf(
            "success" to true,
            "refundId" to refundRequest.id,
            "status" to refundRequest.status,
            "message" to "退款已拒绝，订单状态已恢复"
        ))
    }

    /**
     * 获取退款截止时间信息（用于前端倒计时显示）
     * GET /api/v1/mall/refunds/{refundId}/deadline
     */
    @GetMapping("/refunds/{refundId}/deadline")
    fun getRefundDeadline(@PathVariable refundId: Long): ResponseEntity<Any> {
        val refundMap = orderService.getRefundRequestById(refundId)
        if (refundMap == null) {
            return ResponseEntity.notFound().build()
        }

        // 从Map中获取数据
        val deadlineStr = refundMap["deadline"] as? String
        val deadline = deadlineStr?.let {
            try {
                java.time.LocalDateTime.parse(it)
            } catch (_: Exception) {
                null
            }
        }
        val status = refundMap["status"] as? String ?: ""
        val autoApproved = (refundMap["autoApproved"] as? Number)?.toInt() ?: 0

        val now = java.time.LocalDateTime.now()
        val isExpired = deadline?.isBefore(now) == true
        val remainingSeconds = if (deadline != null && !isExpired) {
            java.time.Duration.between(now, deadline).seconds
        } else {
            0L
        }

        return ResponseEntity.ok(mapOf(
            "refundId" to refundId,
            "status" to status,
            "deadline" to (deadlineStr ?: ""),
            "isExpired" to isExpired,
            "remainingSeconds" to remainingSeconds,
            "autoApproved" to (autoApproved == 1),
            "isFullRefund" to ((refundMap["refundScope"] as? String) == "FULL")
        ))
    }

    /**
     * 触发退款自动批准检查（前端倒计时结束后调用）
     * POST /api/v1/mall/refunds/{refundId}/check-auto-approve
     */
    @PostMapping("/refunds/{refundId}/check-auto-approve")
    fun checkAutoApprove(@PathVariable refundId: Long): ResponseEntity<Any> {
        val refundMap = orderService.getRefundRequestById(refundId)
        if (refundMap == null) {
            return ResponseEntity.notFound().build()
        }

        val status = refundMap["status"] as? String ?: ""

        // 检查是否已经是自动批准状态
        if (status == "AUTO_APPROVED") {
            return ResponseEntity.ok(mapOf(
                "success" to true,
                "alreadyApproved" to true,
                "message" to "退款已经自动批准"
            ))
        }

        // 检查截止时间是否已过
        val deadlineStr = refundMap["deadline"] as? String
        val deadline = deadlineStr?.let {
            try {
                java.time.LocalDateTime.parse(it)
            } catch (_: Exception) {
                null
            }
        }

        if (deadline == null || deadline.isAfter(java.time.LocalDateTime.now())) {
            return ResponseEntity.badRequest().body(mapOf(
                "success" to false,
                "message" to "退款还未到自动批准时间"
            ))
        }

        // 触发自动批准任务执行
        orderService.executeAutoApproveJobs()

        // 重新获取退款申请状态
        val updatedRefund = orderService.getRefundRequestById(refundId)
        val updatedStatus = updatedRefund?.get("status") as? String ?: ""
        val isAutoApproved = updatedStatus == "AUTO_APPROVED"

        return ResponseEntity.ok(mapOf(
            "success" to true,
            "alreadyApproved" to false,
            "autoApproved" to isAutoApproved,
            "status" to updatedStatus,
            "message" to if (isAutoApproved) "退款已自动批准" else "自动批准处理中"
        ))
    }

    /**
     * 商家获取待审批退款列表
     * GET /api/v1/mall/admin/refunds/pending
     */
    @GetMapping("/admin/refunds/pending")
    fun getPendingRefunds(): ResponseEntity<Any> {
        val pendingRefunds = orderService.getPendingRefundRequests()
        return ResponseEntity.ok(mapOf(
            "refundRequests" to pendingRefunds,
            "total" to pendingRefunds.size
        ))
    }

    /**
     * 获取订单中所有申请过退款的商品（按商品维度聚合）
     * GET /api/v1/mall/orders/{orderId}/refund-items
     * 返回订单中所有申请过退款的商品及其最新状态
     */
    @GetMapping("/{orderId}/refund-items")
    fun getOrderRefundItems(
        @PathVariable orderId: Long
    ): ResponseEntity<Any> {
        val result = orderService.getOrderRefundItems(orderId)
        return ResponseEntity.ok(result)
    }

    /**
     * 获取指定商品的退款历史记录
     * GET /api/v1/mall/orders/{orderId}/items/{itemId}/refund-history
     * 返回指定订单商品的所有退款申请记录
     */
    @GetMapping("/{orderId}/items/{itemId}/refund-history")
    fun getItemRefundHistory(
        @PathVariable orderId: Long,
        @PathVariable itemId: Long,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "10") pageSize: Int
    ): ResponseEntity<Any> {
        val result = orderService.getItemRefundHistory(orderId, itemId, page, pageSize)
        return ResponseEntity.ok(result)
    }
}

