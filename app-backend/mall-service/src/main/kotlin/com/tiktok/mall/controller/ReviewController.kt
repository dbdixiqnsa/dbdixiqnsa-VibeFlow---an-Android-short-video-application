package com.tiktok.mall.controller

import com.tiktok.mall.service.ReviewService
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.DeleteMapping

data class CreateReviewRequest(val userId: Long, val orderId: Long, val rating: Int? = null, val content: String? = null)
data class UpdateReviewRequest(val rating: Int? = null, val content: String? = null)

@RestController
@RequestMapping("/api/v1/mall/reviews")
class ReviewController(
    private val reviewService: ReviewService
) {

    @PostMapping("/product/{productId}")
    fun createReview(@PathVariable productId: Long, @RequestBody req: CreateReviewRequest): Map<String, Any> {
        val review = reviewService.createReview(req.userId, req.orderId, productId, req.rating, req.content)
        return mapOf("code" to 200, "message" to "success", "data" to review)
    }

    /**
     * 获取订单中所有商品的评价状态
     * GET /mall/reviews/order/{orderId}/status
     */
    @GetMapping("/order/{orderId}/status")
    fun getReviewStatus(@PathVariable orderId: Long): Map<String, Any> {
        val reviewedMap = reviewService.getReviewedStatusForOrder(orderId)
        return mapOf("code" to 200, "message" to "success", "data" to reviewedMap)
    }

    /**
     * 获取单个商品的评价详情
     * GET /api/v1/mall/reviews/product/{productId}?orderId={orderId}
     */
    @GetMapping("/product/{productId}")
    fun getProductReview(
        @PathVariable productId: Long,
        @RequestParam orderId: Long
    ): Map<String, Any> {
        val review = reviewService.getReviewByProductIdAndOrderId(productId, orderId)
        return if (review != null) {
            mapOf("code" to 200, "message" to "success", "data" to review)
        } else {
            mapOf("code" to 404, "message" to "评价不存在")
        }
    }

    /**
     * 修改商品评价
     * PUT /api/v1/mall/reviews/{reviewId}
     */
    @PutMapping("/{reviewId}")
    fun updateReview(@PathVariable reviewId: Long, @RequestBody req: UpdateReviewRequest): Map<String, Any> {
        val review = reviewService.updateReview(reviewId, req.rating, req.content)
        return mapOf("code" to 200, "message" to "success", "data" to review)
    }

    /**
     * 删除商品评价
     * DELETE /api/v1/mall/reviews/{reviewId}
     */
    @DeleteMapping("/{reviewId}")
    fun deleteReview(@PathVariable reviewId: Long): Map<String, Any> {
        reviewService.deleteReview(reviewId)
        return mapOf("code" to 200, "message" to "success")
    }

    /**
     * 获取商品评价列表（分页）
     * GET /mall/reviews/product/{productId}/list?page=1&pageSize=10
     */
    @GetMapping("/product/{productId}/list")
    fun getProductReviews(
        @PathVariable productId: Long,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestParam(defaultValue = "10") pageSize: Int
    ): Map<String, Any> {
        val result = reviewService.getProductReviews(productId, page, pageSize)
        
        val reviewsData = result.reviews.map { review ->
            mapOf(
                "id" to review.id,
                "userId" to review.userId,
                "nickname" to review.nickname,
                "avatar" to review.avatar,
                "rating" to review.rating,
                "content" to review.content,
                "isRepeatCustomer" to review.isRepeatCustomer,
                "createdAt" to review.createdAt.toString()
            )
        }
        
        return mapOf(
            "code" to 200,
            "message" to "success",
            "data" to mapOf(
                "reviews" to reviewsData,
                "total" to result.total,
                "hasMore" to result.hasMore
            )
        )
    }
}

