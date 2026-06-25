package com.tiktok.mall.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

import com.tiktok.mall.entity.ProductReview

@Repository
interface ProductReviewRepository : JpaRepository<ProductReview, Long> {
    @Query(value = "SELECT product_id, COUNT(*) as cnt FROM product_reviews WHERE product_id IN (:ids) AND status = 1 GROUP BY product_id", nativeQuery = true)
    fun countByProductIds(@Param("ids") ids: List<Long>): List<Array<Any>>

    @Query(value = "SELECT COUNT(*) FROM product_reviews WHERE product_id = :id AND status = 1", nativeQuery = true)
    fun countByProductId(@Param("id") id: Long): Long

    fun findByOrderId(orderId: Long): List<ProductReview>

    fun findByProductIdAndOrderId(productId: Long, orderId: Long): ProductReview?

    // 按时间倒序获取商品评价
    fun findByProductIdAndStatusOrderByCreatedAtDesc(productId: Long, status: Int = 1): List<ProductReview>

    // 分页获取商品评价
    @Query(value = "SELECT * FROM product_reviews WHERE product_id = :productId AND status = 1 ORDER BY created_at DESC LIMIT :limit OFFSET :offset", nativeQuery = true)
    fun findByProductIdWithPagination(@Param("productId") productId: Long, @Param("limit") limit: Int, @Param("offset") offset: Int): List<ProductReview>

    // 统计用户对某商品的订单数量（用于判断回头客）
    // 需要通过orders表关联获取user_id
    @Query(value = "SELECT COUNT(DISTINCT oi.order_id) FROM order_items oi INNER JOIN orders o ON oi.order_id = o.id WHERE o.user_id = :userId AND oi.product_id = :productId AND oi.order_id IS NOT NULL", nativeQuery = true)
    fun countUserOrdersForProduct(@Param("userId") userId: Long, @Param("productId") productId: Long): Long
}

