package com.tiktok.ai.entity

import java.math.BigDecimal

/**
 * Elasticsearch 商品文档
 * 用于全文语义搜索
 */
data class ProductDocument(
    val id: Long,
    val title: String,
    val subtitle: String?,
    val description: String?,
    val brand: String?,
    val categoryId: Long?,
    val storeId: Long,
    val storeName: String?,
    val basePrice: String,
    val sales: Long,
    val isActive: Boolean,
    val createdAt: String,
    val updatedAt: String
)
