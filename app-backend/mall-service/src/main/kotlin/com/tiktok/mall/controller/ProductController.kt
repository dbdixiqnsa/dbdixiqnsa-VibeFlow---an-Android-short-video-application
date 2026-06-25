package com.tiktok.mall.controller

import com.tiktok.mall.service.ProductService
import com.tiktok.mall.service.RecommendService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 商品控制器：对外提供商品详情查询接口
 */
@RestController
@RequestMapping(value = ["/mall/products", "/api/v1/mall/products"])
class ProductController(
    private val productService: ProductService,
    private val recommendService: RecommendService
) {

    /**
     * 获取商品详情（包含图片与 SKU 列表）
     * 直接返回 ProductDetailDto，保持与前端客户端的 DTO 结构一致
     */
    @GetMapping("/{id}")
    fun getProduct(@PathVariable id: Long): ProductService.ProductDetailDto {
        return productService.getProductDetail(id)
    }

    /**
     * 检查商品是否存在（HEAD 请求，不返回响应体）
     * 返回 200 表示存在，返回 404 表示不存在
     */
    @RequestMapping(value = ["/{id}"], method = [RequestMethod.HEAD])
    fun checkProductExists(@PathVariable id: Long) {
        productService.checkProductExists(id)
    }

    /**
     * 检查商品可用性（显式 GET 接口，替代 HEAD 避免网关路由问题）
     * GET /api/v1/mall/products/{id}/available
     * 返回 200 + {id, isAvailable} 表示可用
     */
    @GetMapping("/{id}/available")
    fun checkProductAvailable(@PathVariable id: Long): Map<String, Any> {
        val isAvailable = productService.isProductAvailable(id)
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to mapOf("id" to id, "isAvailable" to isAvailable)
        )
    }

    /**
     * 批量检查商品可用性
     * POST /api/v1/mall/products/batch-available
     * @param requestBody 包含商品ID列表 {"ids": [1,2,3]}
     * @return 每个商品的可用状态
     */
    @PostMapping("/batch-available")
    fun batchCheckAvailability(@RequestBody requestBody: Map<String, List<Long>>): Map<String, Any> {
        val ids = requestBody["ids"] ?: emptyList()
        val results = productService.batchCheckAvailability(ids)
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to results,
            "timestamp" to System.currentTimeMillis()
        )
    }

    /**
     * 获取商品列表 - 支持分页和筛选
     */
    @GetMapping
    fun getProducts(
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int,
        @RequestParam(defaultValue = "comprehensive") sort: String,
        @RequestParam(defaultValue = "desc") order: String,
        @RequestParam categoryId: Long? = null,
        @RequestParam categoryType: String? = null,
        @RequestParam storeId: Long? = null,
        @RequestParam(required = false) excludeStoreId: Long? = null,
        @RequestParam(required = false) excludeProductId: Long? = null,
        @RequestParam(defaultValue = "true") isActive: Boolean = true,
        @RequestParam(defaultValue = "true") storeActiveOnly: Boolean
    ): Map<String, Any> {
        val products = productService.getProducts(
            page = page,
            pageSize = pageSize,
            sort = sort,
            order = order,
            categoryId = categoryId,
            categoryType = categoryType,
            storeId = storeId,
            excludeStoreId = excludeStoreId,
            excludeProductId = excludeProductId,
            storeActiveOnly = storeActiveOnly
        )
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to products,
            "timestamp" to System.currentTimeMillis()
        )
    }

    /**
     * 获取推荐商品（随机商品）
     */
    @GetMapping("/recommend")
    fun getRecommendProducts(
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int
    ): Map<String, Any> {
        val products = productService.getRecommendProducts(
            page = page,
            pageSize = pageSize
        )
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to products,
            "timestamp" to System.currentTimeMillis()
        )
    }

    /**
     * 获取与当前商品相关的推荐商品（基于同分类，排除当前商品）
     * 返回优先来自其他商家的商品，若数量不足再补当前商家商品，支持分页加载
     */
    @GetMapping("/{id}/related")
    fun getRelatedProducts(
        @PathVariable id: Long,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "10") pageSize: Int
    ): Map<String, Any> {
        val products = productService.getRelatedProducts(
            productId = id,
            page = page,
            pageSize = pageSize
        )
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to products,
            "timestamp" to System.currentTimeMillis()
        )
    }

    /**
     * Personalized recommendations endpoint.
     * Optional params: userId, storeId, size (default 3)
     */
    @GetMapping("/recommend/personalized")
    fun getPersonalizedRecommend(
        @RequestParam userId: Long? = null,
        @RequestParam storeId: Long? = null,
        @RequestParam(defaultValue = "3") size: Int = 3
    ): Map<String, Any> {
        return try {
            val resp = recommendService.getPersonalized(userId, storeId, size)
            mapOf("code" to 200, "message" to "success", "data" to resp, "timestamp" to System.currentTimeMillis())
        } catch (e: Exception) {
            // on error return empty response (no global fallback)
            mapOf("code" to 200, "message" to "error", "data" to com.tiktok.mall.service.ProductService.ProductPageResponse(emptyList(), 0, 1, size, false), "timestamp" to System.currentTimeMillis())
        }
    }

    /**
     * 根据分类获取商品
     */
    @GetMapping("/by-category")
    fun getProductsByCategory(
        @RequestParam categoryId: Long,
        @RequestParam categoryType: String,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int
    ): Map<String, Any> {
        val products = productService.getProductsByCategory(
            categoryId = categoryId,
            categoryType = categoryType,
            page = page,
            pageSize = pageSize
        )
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to products,
            "timestamp" to System.currentTimeMillis()
        )
    }

    /**
     * 搜索商品（模糊搜索标题）
     * @param keyword 搜索关键词
     * @param categoryId 可选，限制搜索的分类ID
     * @param categoryType 可选，分类类型（store 或 admin）
     * @param page 页码
     * @param pageSize 每页数量
     */
    @GetMapping("/search")
    fun searchProducts(
        @RequestParam keyword: String,
        @RequestParam(required = false) categoryId: Long? = null,
        @RequestParam(required = false) categoryType: String? = null,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "20") pageSize: Int
    ): Map<String, Any> {
        val products = productService.searchProducts(
            keyword = keyword,
            categoryId = categoryId,
            categoryType = categoryType,
            page = page,
            pageSize = pageSize
        )
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to products,
            "timestamp" to System.currentTimeMillis()
        )
    }
}

