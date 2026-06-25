package com.tiktok.mall.repository

import com.tiktok.mall.entity.RefundRequest
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface RefundRequestRepository : JpaRepository<RefundRequest, Long> {
    /**
     * 根据订单ID查询退款申请（返回一个）
     */
    fun findByOrderId(orderId: Long): RefundRequest?

    /**
     * 根据订单ID查询所有退款申请（返回多个）
     */
    fun findAllByOrderId(orderId: Long): List<RefundRequest>

    /**
     * 根据订单ID列表查询退款申请列表
     */
    fun findByOrderIdIn(orderIds: List<Long>): List<RefundRequest>

    /**
     * 根据用户ID查询退款申请列表
     */
    fun findByUserId(userId: Long): List<RefundRequest>

    /**
     * 根据状态查询退款申请列表
     */
    fun findByStatus(status: String): List<RefundRequest>

    /**
     * 检查订单是否有退款申请
     */
    fun existsByOrderId(orderId: Long): Boolean

    /**
     * 根据订单ID和状态查询退款申请
     */
    fun findByOrderIdAndStatus(orderId: Long, status: String): RefundRequest?
}
