package com.tiktok.mall.service

import com.tiktok.mall.repository.OrderItemRepository
import com.tiktok.mall.repository.OrderRepository
import org.springframework.stereotype.Service
import kotlin.random.Random

@Service
open class RecommendService(
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,
    private val productService: ProductService
) {

    /**
     * Determine preferred category by user's historical orders (most frequently purchased category).
     */
    fun determinePreferredCategoryId(userId: Long): Pair<Long?, String?> {
        try {
            val orders = orderRepository.findByUserId(userId)
            if (orders.isEmpty()) return Pair(null, null)
            val catCount = mutableMapOf<Long, Int>()
            for (o in orders) {
                val items = orderItemRepository.findByOrderId(o.id)
                for (it in items) {
                    try {
                        val prod = productService.getProductDetail(it.productId)
                        val cid = prod.categoryId
                        val ctype = prod.categoryType
                        if (cid != null) {
                            catCount[cid] = (catCount[cid] ?: 0) + 1
                        }
                    } catch (_: Exception) {}
                }
            }
            if (catCount.isEmpty()) return Pair(null, null)
            val preferred = catCount.entries.maxByOrNull { it.value }?.key
            // attempt to find the categoryType by scanning a product with that cid
            if (preferred != null) {
                // search any product with this category id to get type
                val page = productService.getProductsByCategory(preferred, "store", 1, 1)
                val first = page.products.firstOrNull()
                return Pair(preferred, first?.categoryType)
            }
        } catch (_: Exception) {}
        return Pair(null, null)
    }

    /**
     * Personalized recommendations: try preferred category -> store -> global recommend.
     * Returns at most `count` items. Uses in-memory shuffling to rotate results; caller can request next batch by incrementing page parameter.
     */
    fun getPersonalized(userId: Long?, storeId: Long?, count: Int): com.tiktok.mall.service.ProductService.ProductPageResponse {
        try {
            // if user provided, try preferred category
            if (userId != null && userId > 0) {
                val (cid, ctype) = determinePreferredCategoryId(userId)
                if (cid != null) {
                    val resp = productService.getProductsByCategory(cid, ctype ?: "store", 1, 50)
                    val list = resp.products.shuffled(Random(System.currentTimeMillis())).take(count)
                    return com.tiktok.mall.service.ProductService.ProductPageResponse(
                        products = list,
                        totalCount = resp.totalCount,
                        currentPage = 1,
                        pageSize = count,
                        hasNextPage = resp.hasNextPage && resp.totalCount > count
                    )
                }
            }
            // try store-specific
            if (storeId != null && storeId > 0) {
                val resp = productService.getProducts(page = 1, pageSize = 50, storeId = storeId)
                val list = resp.products.shuffled(Random(System.currentTimeMillis())).take(count)
                return com.tiktok.mall.service.ProductService.ProductPageResponse(
                    products = list,
                    totalCount = resp.totalCount,
                    currentPage = 1,
                    pageSize = count,
                    hasNextPage = resp.hasNextPage && resp.totalCount > count
                )
            }
            // no global fallback: return empty when no user/store candidates
            return com.tiktok.mall.service.ProductService.ProductPageResponse(
                products = emptyList(),
                totalCount = 0,
                currentPage = 1,
                pageSize = count,
                hasNextPage = false
            )
        } catch (_: Exception) {
            return com.tiktok.mall.service.ProductService.ProductPageResponse(emptyList(), 0, 1, count, false)
        }
    }
}

