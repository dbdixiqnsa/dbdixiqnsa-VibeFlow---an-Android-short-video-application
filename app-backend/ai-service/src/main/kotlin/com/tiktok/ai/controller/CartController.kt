package com.tiktok.ai.controller

import com.tiktok.ai.service.CartService
import com.tiktok.common.model.ApiResponse
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

data class AddCartItemRequest(
    val userId: Long,
    val skuId: Long,
    val quantity: Int,
    val productId: Long? = null
)

/**
 * 购物车控制器 - 为 AI 助手提供购物车功能
 */
@RestController
@RequestMapping("/api/v1/ai/cart")
class CartController(private val cartService: CartService) {

    /**
     * 添加商品到购物车
     */
    @PostMapping
    fun addItem(@RequestBody req: AddCartItemRequest): ResponseEntity<ApiResponse<CartService.CartDto>> {
        return try {
            val result = cartService.addItemToCart(req.userId, req.skuId, req.quantity, req.productId)
            ResponseEntity.ok(ApiResponse.success(result, "添加成功"))
        } catch (e: IllegalArgumentException) {
            ResponseEntity.badRequest().body(ApiResponse.error(400, e.message ?: "请求参数错误"))
        } catch (e: NoSuchElementException) {
            ResponseEntity.status(404).body(ApiResponse.error(404, e.message ?: "未找到资源"))
        } catch (e: Exception) {
            ResponseEntity.status(500).body(ApiResponse.error(500, e.message ?: "系统内部错误"))
        }
    }

    /**
     * 获取用户购物车
     */
    @GetMapping("/{userId}")
    fun getCart(@PathVariable userId: Long): ResponseEntity<ApiResponse<CartService.CartDto>> {
        val cart = cartService.getCartByUserId(userId)
        return ResponseEntity.ok(ApiResponse.success(cart))
    }

    /**
     * 删除购物车项
     */
    @DeleteMapping("/{userId}/sku/{skuId}")
    fun removeItem(@PathVariable userId: Long, @PathVariable skuId: Long): ResponseEntity<ApiResponse<Unit>> {
        cartService.removeItemFromCart(userId, skuId)
        return ResponseEntity.ok(ApiResponse.success(null, "删除成功"))
    }

    data class UpdateCartItemRequest(
        val skuId: Long? = null,
        val productId: Long? = null,
        val quantity: Int
    )

    /**
     * 更新购物车项数量
     */
    @PutMapping("/{userId}/items")
    fun updateItemQuantity(
        @PathVariable userId: Long,
        @RequestBody req: UpdateCartItemRequest
    ): ResponseEntity<ApiResponse<Unit>> {
        return try {
            cartService.setCartItemQuantity(userId, req.skuId, req.productId, req.quantity)
            ResponseEntity.ok(ApiResponse.success(null, "更新成功"))
        } catch (e: IllegalArgumentException) {
            ResponseEntity.badRequest().body(ApiResponse.error(400, e.message ?: "请求参数错误"))
        } catch (e: Exception) {
            ResponseEntity.status(500).body(ApiResponse.error(500, e.message ?: "系统内部错误"))
        }
    }
}
