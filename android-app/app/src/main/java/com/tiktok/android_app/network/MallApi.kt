package com.tiktok.android_app.network

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.model.MallProduct
import com.tiktok.android_app.model.ProductPageResponse
import retrofit2.http.HTTP

data class ProductAvailabilityResponse(
    val id: Long,
    val isAvailable: Boolean
)

data class ProductSkuDto(val id: Long, val skuCode: String?, val attrs: String?, val price: String, val marketPrice: String?)
data class ProductDetailResponse(
    val id: Long,
    val title: String,
    val subtitle: String?,
    val description: String?,
    val brand: String?,
    // Backend returns category_id / category_type / category_name — map those fields here
    val categoryId: Long?,
    val categoryType: String?,
    val categoryName: String?,
    val basePrice: String,
    val images: List<Map<String, Any>>?,
    val skus: List<ProductSkuDto>?,
    val storeId: Long?,
    val storeName: String?,
    val storeLogoUrl: String?,
    val storeDescription: String?
)

data class AddCartRequest(val userId: Long, val skuId: Long, val quantity: Int, val productId: Long? = null)
// 订单项类型枚举
enum class ItemType {
    SKU,      // 有规格商品，使用 skuId
    PRODUCT   // 无规格商品，使用 productId
}

// 创建订单项请求
data class CreateOrderItem(
    val skuId: Long? = null,       // SKU ID（仅 ItemType.SKU 时使用）
    val productId: Long? = null,   // 商品 ID（仅 ItemType.PRODUCT 时使用）
    val quantity: Int,
    val itemType: ItemType          // 标识是 SKU 还是商品
)
data class CreateOrderRequest(val userId: Long, val shippingAddressId: Long?, val paymentMethod: String?, val fromCart: Boolean = false, val items: List<CreateOrderItem>? = null, val remark: String? = null, val couponId: Long? = null)
data class UpdateCartItemRequest(val skuId: Long? = null, val productId: Long? = null, val quantity: Int)

data class CategoryResponse(
    val id: Long,
    val storeId: Long,
    val name: String,
    val description: String?,
    val sortOrder: Int
)

data class AdminCategoryResponse(
    val id: Long,
    val name: String,
    val description: String?,
    val parent_id: Long?,
    val level: Int,
    val sort_order: Int,
    val icon_url: String?,
    val is_active: Int,
    val created_by: Long,
    val updated_by: Long?,
    val created_at: String,
    val updated_at: String,
    val createdByUserName: String?,
    val updatedByUserName: String?
)

data class BatchAvailabilityRequest(val ids: List<Long>)

interface MallApi {
    @GET("mall/products/{id}")
    fun getProduct(@Path("id") id: Long): Call<ProductDetailResponse>

    /**
     * 检查商品是否存在（只检查，不返回完整数据，更轻量）
     * HEAD 请求只返回响应头，通过判断 HTTP 状态码确定商品是否存在
     */
    @HTTP(method = "HEAD", path = "mall/products/{id}", hasBody = false)
    fun checkProductExists(@Path("id") id: Long): Call<Void>

    /**
     * 检查商品可用性（显式 GET 接口，替代 HEAD 避免网关路由问题）
     * 返回 200 表示可用，返回 404 表示商品不存在
     * 只返回商品 ID 和可用性状态，不返回完整数据
     */
    @GET("mall/products/{id}/available")
    fun checkProductAvailable(@Path("id") id: Long): Call<ApiResponse<ProductAvailabilityResponse>>

    /**
     * 批量检查商品可用性
     * POST /mall/products/batch-available
     * 请求体: {"ids": [1, 2, 3]}
     * 返回: {"code":200,"data":{"1":true,"2":false,"3":true}}
     */
    @POST("mall/products/batch-available")
    fun batchCheckAvailability(@Body body: BatchAvailabilityRequest): Call<ApiResponse<Map<Long, Boolean>>>

    @GET("mall/carts/{userId}")
    fun getCart(@Path("userId") userId: Long): Call<Map<String, Any>>

    @POST("mall/carts")
    fun addCartItem(@Body req: AddCartRequest): Call<Any>

    @PUT("mall/carts/{userId}/items")
    fun updateCartItem(@Path("userId") userId: Long, @Body req: UpdateCartItemRequest): Call<Any>

    @POST("mall/orders")
    fun createOrder(@Body req: CreateOrderRequest): Call<Map<String, Any>>

    @POST("mall/payments/{orderId}/mock")
    fun mockPay(
        @Path("orderId") orderId: Long,
        @Query("alipayTradeNo") alipayTradeNo: String? = null
    ): Call<Map<String, Any>>

    @GET("mall/categories/random")
    fun getRandomCategories(@retrofit2.http.Query("limit") limit: Int = 12): Call<ApiResponse<List<CategoryResponse>>>

    @GET("mall/categories/system")
    fun getSystemCategories(): Call<ApiResponse<List<AdminCategoryResponse>>>

    // Mall service exposes endpoints under /api/v1/mall/categories (BASE_URL already contains /api/v1/)
    @GET("mall/categories/store/{storeId}")
    fun getCategoriesByStore(@retrofit2.http.Path("storeId") storeId: Long): Call<Map<String, Any>>

    @GET("mall/categories/system")
    fun getMallSystemCategories(): Call<Map<String, Any>>

    @GET("api/categories/admin-categories")
    fun getAllAdminCategories(): Call<Map<String, List<AdminCategoryResponse>>>

    // 获取商品列表 - 支持分页和筛选
    @GET("mall/products")
    fun getProducts(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20,
        @Query("sort") sort: String? = null,
        @Query("order") order: String? = null,
        @Query("categoryId") categoryId: Long? = null,
        @Query("categoryType") categoryType: String? = null, // 'store' or 'admin'
        @Query("storeId") storeId: Long? = null,
        @Query("excludeStoreId") excludeStoreId: Long? = null,
        @Query("excludeProductId") excludeProductId: Long? = null,
        @Query("isActive") isActive: Boolean? = true, // 只获取上架商品
        @Query("storeActiveOnly") storeActiveOnly: Boolean = true // 只获取正常营业店铺的商品
    ): Call<ApiResponse<ProductPageResponse>>

    // 获取推荐商品（随机商品）
    @GET("mall/products/recommend")
    fun getRecommendProducts(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20
    ): Call<ApiResponse<ProductPageResponse>>

    // 获取与指定商品相关的推荐商品（详情页专用）
    @GET("mall/products/{id}/related")
    fun getRelatedProducts(
        @Path("id") id: Long,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 10
    ): Call<ApiResponse<ProductPageResponse>>

    // 根据分类获取商品
    @GET("mall/products/by-category")
    fun getProductsByCategory(
        @Query("categoryId") categoryId: Long,
        @Query("categoryType") categoryType: String, // 'store' or 'admin'
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20
    ): Call<ApiResponse<ProductPageResponse>>

    // 获取店铺分类
    @GET("mall/categories")
    fun getCategories(
        @Query("storeId") storeId: Long? = null,
        @Query("type") type: String? = null
    ): Call<ApiResponse<List<com.tiktok.android_app.model.Category>>>

    // 搜索商品（模糊搜索标题）
    @GET("mall/products/search")
    fun searchProducts(
        @Query("keyword") keyword: String,
        @Query("categoryId") categoryId: Long? = null,
        @Query("categoryType") categoryType: String? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20
    ): Call<ApiResponse<ProductPageResponse>>

    // ==================== 订单相关API ====================

    // 获取用户订单列表
    @GET("mall/orders/user/{userId}")
    fun getUserOrders(
        @Path("userId") userId: Long,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 20,
        @Query("status") status: String? = null
    ): Call<Map<String, Any>>

    // 获取订单详情
    @GET("mall/orders/{orderId}")
    fun getOrderDetail(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    /**
     * 获取订单详情（含计算后的显示状态）
     * 根据退款商品的实际状态计算订单显示状态
     * GET /api/v1/mall/orders/{orderId}/detail
     */
    @GET("mall/orders/{orderId}/detail")
    fun getOrderDetailWithCalculatedStatus(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // 订单支付（支付宝）
    @POST("mall/orders/{orderId}/pay/alipay")
    fun payOrderWithAlipay(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // 订单支付（微信）
    @POST("mall/orders/{orderId}/pay/wechat")
    fun payOrderWithWechat(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // 取消订单
    @POST("mall/orders/{orderId}/cancel")
    fun cancelOrder(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // 确认支付成功（将冻结的优惠券标记为已使用）
    @POST("mall/orders/{orderId}/confirm-payment")
    fun confirmPayment(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // 确认收货
    @POST("mall/orders/{orderId}/confirm")
    fun confirmReceive(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // ==================== 调试API ====================

    // 调试接口：将订单过期时间设置为10秒后（用于测试过期自动处理）
    @POST("mall/debug/orders/{orderId}/expire")
    fun debugSetOrderExpire(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // 更新订单状态（用于过期等场景）
    @POST("mall/orders/{orderId}/status")
    fun updateOrderStatus(
        @Path("orderId") orderId: Long,
        @Query("status") status: String
    ): Call<Map<String, Any>>

    // 订单过期处理（同时更新状态并恢复优惠券）
    @POST("mall/orders/{orderId}/expire")
    fun expireOrder(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // 恢复订单使用的优惠券（不改变订单状态）
    @POST("mall/orders/{orderId}/restore-coupon")
    fun restoreCoupon(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // 删除订单
    @DELETE("mall/orders/{orderId}")
    fun deleteOrder(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    // ==================== 退款相关API ====================

    /**
     * 申请退款（支持多商品）
     * POST /api/v1/mall/orders/{orderId}/refund
     */
    @POST("mall/orders/{orderId}/refund")
    fun applyRefund(
        @Path("orderId") orderId: Long,
        @Body req: ApplyRefundRequest
    ): Call<Map<String, Any>>

    /**
     * 查询订单退款状态
     * GET /api/v1/mall/orders/{orderId}/refund
     */
    @GET("mall/orders/{orderId}/refund")
    fun getRefundStatus(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    /**
     * 用户查询自己的退款列表
     * GET /api/v1/mall/orders/user/{userId}/refunds
     */
    @GET("mall/orders/user/{userId}/refunds")
    fun getUserRefunds(
        @Path("userId") userId: Long
    ): Call<Map<String, Any>>

    /**
     * 获取退款申请详情（包含商品明细）
     * GET /api/v1/mall/refunds/{refundId}
     */
    @GET("mall/refunds/{refundId}")
    fun getRefundDetail(
        @Path("refundId") refundId: Long
    ): Call<Map<String, Any>>

    /**
     * 获取订单的历史退款记录（分页）
     * GET /api/v1/mall/orders/{orderId}/refund-history
     */
    @GET("mall/orders/{orderId}/refund-history")
    fun getRefundHistory(
        @Path("orderId") orderId: Long,
        @Query("excludeRefundId") excludeRefundId: Long,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Call<Map<String, Any>>

    /**
     * 获取订单中所有申请过退款的商品
     * GET /api/v1/mall/orders/{orderId}/refund-items
     */
    @GET("mall/orders/{orderId}/refund-items")
    fun getOrderRefundItems(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    /**
     * 获取指定商品的退款历史记录
     * GET /api/v1/mall/orders/{orderId}/items/{itemId}/refund-history
     */
    @GET("mall/orders/{orderId}/items/{itemId}/refund-history")
    fun getItemRefundHistory(
        @Path("orderId") orderId: Long,
        @Path("itemId") itemId: Long,
        @Query("page") page: Int,
        @Query("pageSize") pageSize: Int
    ): Call<Map<String, Any>>

    /**
     * 取消退款申请
     * POST /api/v1/mall/refunds/{refundId}/cancel
     */
    @POST("mall/refunds/{refundId}/cancel")
    fun cancelRefund(
        @Path("refundId") refundId: Long
    ): Call<Map<String, Any>>

    /**
     * 获取退款截止时间信息（用于倒计时显示）
     * GET /api/v1/mall/refunds/{refundId}/deadline
     */
    @GET("mall/refunds/{refundId}/deadline")
    fun getRefundDeadline(
        @Path("refundId") refundId: Long
    ): Call<Map<String, Any>>

    /**
     * 触发退款自动批准检查（倒计时结束后调用）
     * POST /api/v1/mall/refunds/{refundId}/check-auto-approve
     */
    @POST("mall/refunds/{refundId}/check-auto-approve")
    fun checkAutoApprove(
        @Path("refundId") refundId: Long
    ): Call<Map<String, Any>>

    // ==================== 评价相关API ====================

    /**
     * 单个商品确认收货
     * POST /api/v1/mall/orders/{orderId}/items/{itemId}/confirm
     */
    @POST("mall/orders/{orderId}/items/{itemId}/confirm")
    fun confirmReceiveItem(
        @Path("orderId") orderId: Long,
        @Path("itemId") itemId: Long
    ): Call<Map<String, Any>>

    /**
     * 创建商品评价
     * POST /mall/reviews/product/{productId}
     */
    @POST("mall/reviews/product/{productId}")
    fun createReview(
        @Path("productId") productId: Long,
        @Body req: CreateReviewRequest
    ): Call<Map<String, Any>>

    /**
     * 获取订单中商品的评价状态
     * GET /mall/reviews/order/{orderId}/status
     */
    @GET("mall/reviews/order/{orderId}/status")
    fun getReviewStatus(
        @Path("orderId") orderId: Long
    ): Call<Map<String, Any>>

    /**
     * 获取单个商品的评价详情
     * GET /mall/reviews/product/{productId}
     */
    @GET("mall/reviews/product/{productId}")
    fun getProductReview(
        @Path("productId") productId: Long,
        @Query("orderId") orderId: Long
    ): Call<Map<String, Any>>

    /**
     * 删除商品评价
     * DELETE /mall/reviews/{reviewId}
     */
    @DELETE("mall/reviews/{reviewId}")
    fun deleteReview(
        @Path("reviewId") reviewId: Long
    ): Call<Map<String, Any>>

    /**
     * 修改商品评价
     * PUT /mall/reviews/{reviewId}
     */
    @PUT("mall/reviews/{reviewId}")
    fun updateReview(
        @Path("reviewId") reviewId: Long,
        @Body req: UpdateReviewRequest
    ): Call<Map<String, Any>>

    /**
     * 获取商品评价列表（分页）
     * GET /mall/reviews/product/{productId}/list?page=1&pageSize=10
     */
    @GET("mall/reviews/product/{productId}/list")
    fun getProductReviews(
        @Path("productId") productId: Long,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 10
    ): Call<Map<String, Any>>
}

/**
 * 退款申请请求（支持多商品）
 */
data class ApplyRefundRequest(
    val userId: Long,
    val orderId: Long,
    val items: List<RefundItemRequest>,  // 多个商品
    val reason: String,
    val refundScope: String,  // FULL=整单退款, PARTIAL=部分退款
    val amount: String? = null  // 可空，后端自动计算
)

/**
 * 退款商品请求
 */
data class RefundItemRequest(
    val orderItemId: Long,
    val quantity: Int
)

/**
 * 商品评价请求
 */
data class CreateReviewRequest(
    val userId: Long,
    val orderId: Long,
    val rating: Int? = null,
    val content: String? = null
)

/**
 * 修改评价请求
 */
data class UpdateReviewRequest(
    val rating: Int? = null,
    val content: String? = null
)

// ==================== 评价列表相关 ====================

data class ReviewItem(
    val id: Long,
    val userId: Long,
    val nickname: String,
    val avatar: String?,
    val rating: Int?,
    val content: String?,
    val isRepeatCustomer: Boolean,
    val createdAt: String
)

data class ReviewListResponse(
    val reviews: List<ReviewItem>,
    val total: Long,
    val hasMore: Boolean
)
