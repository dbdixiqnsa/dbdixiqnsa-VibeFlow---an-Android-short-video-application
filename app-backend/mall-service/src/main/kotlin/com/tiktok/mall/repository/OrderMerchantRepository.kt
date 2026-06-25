package com.tiktok.mall.repository

import com.tiktok.mall.entity.OrderMerchant
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/**
 * 订单-商家关联Repository
 */
@Repository
interface OrderMerchantRepository : JpaRepository<OrderMerchant, Long> {

    /**
     * 根据订单ID查询所有商家关联记录
     */
    fun findByOrderId(orderId: Long): List<OrderMerchant>

    /**
     * 根据订单ID和店铺ID查询
     */
    fun findByOrderIdAndStoreId(orderId: Long, storeId: Long): OrderMerchant?

    /**
     * 根据店铺ID查询
     */
    fun findByStoreId(storeId: Long): List<OrderMerchant>

    /**
     * 检查订单和店铺关联是否存在
     */
    fun existsByOrderIdAndStoreId(orderId: Long, storeId: Long): Boolean
}
