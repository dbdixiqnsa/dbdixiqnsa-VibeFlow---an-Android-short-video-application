package com.tiktok.mall.repository

import com.tiktok.mall.entity.RefundItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface RefundItemRepository : JpaRepository<RefundItem, Long> {
    /**
     * 根据退款申请ID查询所有退款商品
     */
    fun findByRefundRequestId(refundRequestId: Long): List<RefundItem>

    /**
     * 根据订单项ID查询退款商品
     */
    fun findByOrderItemId(orderItemId: Long): RefundItem?

    /**
     * 根据店铺ID查询待处理的退款商品
     */
    fun findByStoreIdAndRefundStatus(storeId: Long, refundStatus: String): List<RefundItem>

    /**
     * 根据退款申请ID和状态查询退款商品
     */
    fun findByRefundRequestIdAndRefundStatus(refundRequestId: Long, refundStatus: String): List<RefundItem>

    /**
     * 检查退款申请下是否有指定状态的商品
     */
    fun existsByRefundRequestIdAndRefundStatus(refundRequestId: Long, refundStatus: String): Boolean
}
