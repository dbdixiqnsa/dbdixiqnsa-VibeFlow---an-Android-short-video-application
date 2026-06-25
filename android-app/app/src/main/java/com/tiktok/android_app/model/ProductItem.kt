package com.tiktok.android_app.model

data class ProductItem(
    val id: Long,
    val title: String,
    val price: String,
    val imageUrl: String? = null,
    val sales: Long? = null,
    val createdAt: String? = null,
    val categoryId: Long? = null,
    val categoryType: String? = null
)
 

data class CategoryItem(
    val id: Long,
    val name: String,
    val type: String,
    val productCount: Int
)