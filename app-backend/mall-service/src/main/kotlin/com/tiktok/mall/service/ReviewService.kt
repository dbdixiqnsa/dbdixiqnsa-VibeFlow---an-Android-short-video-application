package com.tiktok.mall.service

import com.tiktok.mall.entity.ItemShippingStatus
import com.tiktok.mall.entity.ProductReview
import com.tiktok.mall.repository.OrderItemRepository
import com.tiktok.mall.repository.OrderRepository
import com.tiktok.mall.repository.ProductReviewRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import javax.sql.DataSource
import org.springframework.jdbc.core.JdbcTemplate

data class ReviewWithUser(
    val id: Long,
    val userId: Long,
    val nickname: String,
    val avatar: String?,
    val rating: Int?,
    val content: String?,
    val isRepeatCustomer: Boolean,
    val createdAt: LocalDateTime
)

data class ReviewListResult(
    val reviews: List<ReviewWithUser>,
    val total: Long,
    val hasMore: Boolean
)

@Service
open class ReviewService(
    private val productReviewRepository: ProductReviewRepository,
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,
    private val dataSource: DataSource
) {
    private val jdbcTemplate = JdbcTemplate(dataSource)

    /**
     * 创建商品评价
     * 验证条件：
     * 1. 订单存在且属于当前用户
     * 2. 订单中包含该商品
     * 3. 该商品已确认收货（shipping_status 为 RECEIVED 或 DELIVERED）
     * 4. 该商品尚未评价
     */
    @Transactional
    open fun createReview(userId: Long, orderId: Long, productId: Long, rating: Int?, content: String?): ProductReview {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在: $orderId") }
        if (order.userId != userId) throw IllegalAccessException("订单不属于当前用户")

        // 查找订单中的该商品
        val items = orderItemRepository.findByOrderId(orderId)
        val orderItem = items.find { it.productId == productId }
            ?: throw IllegalArgumentException("订单不包含该商品，无法评论")

        // 检查该商品是否已确认收货（RECEIVED 或 DELIVERED）
        val receivedStatuses = setOf(ItemShippingStatus.RECEIVED, ItemShippingStatus.DELIVERED)
        if (!receivedStatuses.contains(orderItem.shippingStatus)) {
            throw IllegalStateException("该商品${orderItem.shippingStatus.displayName}，确认收货后才能评价")
        }

        // 检查该商品是否已评价
        if (orderItem.reviewed) {
            throw IllegalStateException("该商品已评价，无法重复评价")
        }

        // 创建评价
        val review = ProductReview(productId = productId, userId = userId, rating = rating, content = content, orderId = orderId, updatedAt = LocalDateTime.now())
        val savedReview = productReviewRepository.save(review)

        // 更新订单项的reviewed状态为已评价
        orderItem.reviewed = true
        orderItem.updatedAt = LocalDateTime.now()
        orderItemRepository.save(orderItem)

        return savedReview
    }

    /**
     * 获取商品评价数量
     */
    fun countReviewsForProduct(productId: Long): Long {
        return productReviewRepository.countByProductId(productId)
    }

    /**
     * 获取订单中所有商品的评价状态
     * 返回每个商品的productId到reviewed状态的映射
     */
    fun getReviewedStatusForOrder(orderId: Long): Map<Long, Boolean> {
        val items = orderItemRepository.findByOrderId(orderId)
        return items.associate { it.productId to it.reviewed }
    }

    /**
     * 根据商品ID和订单ID获取评价详情
     */
    fun getReviewByProductIdAndOrderId(productId: Long, orderId: Long): ProductReview? {
        return productReviewRepository.findByProductIdAndOrderId(productId, orderId)
    }

    /**
     * 修改商品评价
     */
    @Transactional
    open fun updateReview(reviewId: Long, rating: Int?, content: String?): ProductReview {
        val review = productReviewRepository.findById(reviewId)
            .orElseThrow { NoSuchElementException("评价不存在: $reviewId") }

        rating?.let { review.rating = it }
        content?.let { review.content = it }
        review.updatedAt = LocalDateTime.now()

        return productReviewRepository.save(review)
    }

    /**
     * 删除商品评价
     */
    @Transactional
    open fun deleteReview(reviewId: Long) {
        val review = productReviewRepository.findById(reviewId)
            .orElseThrow { NoSuchElementException("评价不存在: $reviewId") }

        // 更新订单项的reviewed状态
        val orderId = review.orderId ?: return
        val productId = review.productId
        val orderItem = orderItemRepository.findByOrderIdAndProductId(orderId, productId)
        orderItem?.let {
            it.reviewed = false
            it.updatedAt = LocalDateTime.now()
            orderItemRepository.save(it)
        }

        productReviewRepository.deleteById(reviewId)
    }

    /**
     * 判断用户是否是回头客（对该商品有多笔订单）
     */
    open fun isRepeatCustomer(userId: Long, productId: Long): Boolean {
        val orderCount = productReviewRepository.countUserOrdersForProduct(userId, productId)
        return orderCount > 1
    }

    /**
     * 分页获取商品评价列表（包含用户信息）
     */
    @Transactional(readOnly = true)
    open fun getProductReviews(productId: Long, page: Int = 1, pageSize: Int = 10): ReviewListResult {
        val offset = (page - 1) * pageSize
        
        // 获取分页评价
        val reviews = productReviewRepository.findByProductIdWithPagination(productId, pageSize, offset)
        
        // 获取总数
        val total = productReviewRepository.countByProductId(productId)
        
        // 转换为包含用户信息的评价列表
        val reviewWithUserList = reviews.map { review ->
            // 获取用户信息
            val userInfo = getUserInfo(review.userId)
            
            // 判断是否回头客
            val isRepeat = isRepeatCustomer(review.userId, productId)
            
            ReviewWithUser(
                id = review.id,
                userId = review.userId,
                nickname = userInfo.first,
                avatar = userInfo.second,
                rating = review.rating,
                content = review.content,
                isRepeatCustomer = isRepeat,
                createdAt = review.createdAt
            )
        }
        
        val hasMore = (offset + reviews.size) < total
        
        return ReviewListResult(
            reviews = reviewWithUserList,
            total = total,
            hasMore = hasMore
        )
    }

    /**
     * 获取用户信息（昵称和头像）
     */
    private fun getUserInfo(userId: Long): Pair<String, String?> {
        return try {
            val sql = "SELECT nickname, avatar FROM users WHERE id = ?"
            val result = jdbcTemplate.queryForObject(sql, arrayOf(userId)) { rs, _ ->
                Pair(rs.getString("nickname"), rs.getString("avatar"))
            }
            result ?: Pair("匿名用户", null)
        } catch (e: Exception) {
            Pair("匿名用户", null)
        }
    }
}

