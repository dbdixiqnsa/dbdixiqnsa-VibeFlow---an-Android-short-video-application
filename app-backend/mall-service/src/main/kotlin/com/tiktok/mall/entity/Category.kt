package com.tiktok.mall.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 商品分类实体，对应数据库表 `categories`
 */
@Entity
@Table(name = "categories")
data class Category(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "store_id", nullable = false)
    val storeId: Long,

    @Column(length = 100, nullable = false)
    val name: String,

    @Column(columnDefinition = "TEXT")
    val description: String? = null,

    @Column(name = "sort_order", columnDefinition = "INT DEFAULT 0")
    val sortOrder: Int = 0,

    @Column(name = "is_active", columnDefinition = "TINYINT DEFAULT 1")
    val isActive: Boolean = true,

    @Column(name = "created_at")
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at")
    val updatedAt: LocalDateTime = LocalDateTime.now()
) {
    // JPA需要的无参数构造函数
    constructor() : this(
        id = 0,
        storeId = 0,
        name = "",
        description = null,
        sortOrder = 0,
        isActive = true,
        createdAt = LocalDateTime.now(),
        updatedAt = LocalDateTime.now()
    )
}