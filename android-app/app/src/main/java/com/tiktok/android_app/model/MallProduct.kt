package com.tiktok.android_app.model

data class MallProduct(
    val id: Long,
    val storeId: Long,
    val title: String,
    val subtitle: String? = null,
    val description: String? = null,
    val brand: String? = null,
    val categoryId: Long? = null,
    val categoryType: String? = null, // 'store' or 'admin'
    val basePrice: String, // 格式化为字符串，如 "¥199.99"
    val isActive: Boolean = true,
    val isDeleted: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    // 关联数据
    val storeName: String? = null,
    val storeLogoUrl: String? = null,
    val sales: Long? = null,
    val images: List<String>? = null, // 图片URL列表
    val coverImage: String? = null, // 封面图片URL
    val skus: List<ProductSku>? = null
)

data class ProductSku(
    val id: Long,
    val skuCode: String? = null,
    val attrs: String? = null, // SKU规格属性，作为字符串存储/展示，例如 "颜色:白 容量:128G"
    val price: String, // 格式化为字符串，如 "¥199.99"
    val marketPrice: String? = null // 格式化为字符串，如 "¥299.99"
)

// 商品分页响应
data class ProductPageResponse(
    val products: List<MallProduct>,
    val totalCount: Long,
    val currentPage: Int,
    val pageSize: Int,
    val hasNextPage: Boolean
)