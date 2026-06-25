package com.tiktok.mall.entity

import java.time.LocalDateTime
import javax.persistence.*

@Entity
@Table(name = "product_reviews")
data class ProductReview(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0,

    @Column(name = "product_id", nullable = false)
    var productId: Long = 0,

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0,

    @Column(name = "rating")
    var rating: Int? = null,

    @Column(name = "order_id")
    var orderId: Long? = null,

    @Column(name = "content", columnDefinition = "TEXT")
    var content: String? = null,

    @Column(name = "status", nullable = false)
    var status: Int = 1, // 1 = visible, 0 = hidden/deleted

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null
) {
    // JPA需要的无参构造函数
    constructor() : this(
        id = 0,
        productId = 0,
        userId = 0,
        rating = null,
        orderId = null,
        content = null,
        status = 1,
        createdAt = LocalDateTime.now(),
        updatedAt = null
    )
}

