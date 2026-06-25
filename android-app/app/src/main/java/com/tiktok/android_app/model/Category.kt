package com.tiktok.android_app.model

data class Category(
    val id: Long,
    val name: String? = null,
    val type: String? = null, // 'store' or 'admin'
    val description: String? = null,
    val productCount: Long? = null,
    val parentId: Long? = null,
    val level: Int? = null,
    val sortOrder: Int? = null,
    val iconUrl: String? = null,
    val isActive: Boolean? = null,
    val storeId: Long? = null
)