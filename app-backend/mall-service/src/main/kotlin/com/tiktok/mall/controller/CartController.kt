package com.tiktok.mall.controller

import com.tiktok.mall.service.CartService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class AddCartItemRequest(
    val userId: Long,
    val skuId: Long,
    val quantity: Int,
    val productId: Long? = null
)

/**
 * 购物车控制器
 */
@RestController
@RequestMapping("/api/v1/mall/carts")
class CartController(private val cartService: CartService) {
    private val logger = org.slf4j.LoggerFactory.getLogger(CartController::class.java)

    @PostMapping
    fun addItem(@RequestBody req: AddCartItemRequest): ResponseEntity<Any> {
        return try {
            val cart = cartService.addItemToCart(req.userId, req.skuId, req.quantity, req.productId)
            ResponseEntity.ok(cart)
        } catch (e: IllegalArgumentException) {
            logger.warn("Bad request when adding cart item: ${e.message}", e)
            ResponseEntity.badRequest().body(mapOf("code" to 400, "message" to (e.message ?: "请求参数错误")))
        } catch (e: NoSuchElementException) {
            logger.warn("Resource not found when adding cart item: ${e.message}", e)
            ResponseEntity.status(404).body(mapOf("code" to 404, "message" to (e.message ?: "未找到资源")))
        } catch (e: Exception) {
            logger.error("Unexpected error adding cart item", e)
            ResponseEntity.status(500).body(mapOf("code" to 500, "message" to (e.message ?: "系统内部错误")))
        }
    }

    @GetMapping("/{userId}")
    fun getCart(@PathVariable userId: Long): ResponseEntity<Any> {
        val cart = cartService.getCartByUserId(userId)
        return ResponseEntity.ok(cart)
    }

    @DeleteMapping("/{userId}/sku/{skuId}")
    fun removeItem(@PathVariable userId: Long, @PathVariable skuId: Long): ResponseEntity<Any> {
        cartService.removeItemFromCart(userId, skuId)
        return ResponseEntity.noContent().build()
    }

    data class UpdateCartItemRequest(
        val skuId: Long? = null,
        val productId: Long? = null,
        val quantity: Int
    )

    @PutMapping("/{userId}/items")
    fun updateItemQuantity(@PathVariable userId: Long, @RequestBody req: UpdateCartItemRequest): ResponseEntity<Any> {
        return try {
            cartService.setCartItemQuantity(userId, req.skuId, req.productId, req.quantity)
            ResponseEntity.ok(mapOf("code" to 200, "message" to "ok"))
        } catch (e: IllegalArgumentException) {
            logger.warn("Bad request when updating cart item: ${e.message}", e)
            ResponseEntity.badRequest().body(mapOf("code" to 400, "message" to (e.message ?: "请求参数错误")))
        } catch (e: Exception) {
            logger.error("Unexpected error updating cart item", e)
            ResponseEntity.status(500).body(mapOf("code" to 500, "message" to (e.message ?: "系统内部错误")))
        }
    }
}

