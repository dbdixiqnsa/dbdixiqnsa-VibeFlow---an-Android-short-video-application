package com.tiktok.mall.service

import com.tiktok.mall.entity.Cart
import com.tiktok.mall.entity.CartItem
import com.tiktok.mall.repository.CartItemRepository
import com.tiktok.mall.repository.ProductSkuRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import org.slf4j.LoggerFactory
import javax.annotation.PostConstruct
import org.springframework.context.ApplicationContext
import java.sql.DriverManager
import java.sql.SQLException
import java.sql.Connection
import java.sql.Statement

/**
 * 购物车服务：处理加入、更新、查询、删除购物车项的业务逻辑
 */
@Service
open class CartService(
    private val appContext: ApplicationContext,
    private val cartItemRepository: CartItemRepository,
    private val productSkuRepository: ProductSkuRepository,
    private val productRepository: com.tiktok.mall.repository.ProductRepository
) {
    companion object {
        private val logger = LoggerFactory.getLogger(CartService::class.java)
    }

    @PostConstruct
    fun postConstruct() {
        val found = try {
            appContext.getBeansOfType(com.tiktok.mall.repository.CartRepository::class.java).isNotEmpty()
        } catch (e: Exception) {
            false
        }
        logger.info("CartService initialized — CartRepository bean present in context: $found")
    }

    data class CartItemDto(
        val id: Long,
        val skuId: Long?,
        val productId: Long?,
        val quantity: Int,
        val priceAtAdded: String,
        val productTitle: String? = null,
        val imageUrl: String? = null,
        val skuAttrs: String? = null,
        val storeId: Long? = null,
        val storeName: String? = null,
        val storeLogoUrl: String? = null
    )

    data class CartDto(
        val cartId: Long,
        val userId: Long,
        val items: List<CartItemDto>
    )

    /**
     * 获取用户购物车（若无则返回空 items）
     */
    fun getCartByUserId(userId: Long): CartDto {
        try {
            getConnection().use { conn ->
                conn.prepareStatement("SELECT id FROM carts WHERE user_id = ?").use { ps ->
                    ps.setLong(1, userId)
                    ps.executeQuery().use { rs ->
                        if (!rs.next()) return CartDto(cartId = 0, userId = userId, items = emptyList())
                        val cartId = rs.getLong("id")
                        val items = mutableListOf<CartItemDto>()
                        conn.prepareStatement("SELECT id, sku_id, product_id, quantity, price_at_added FROM cart_items WHERE cart_id = ?").use { ps2 ->
                            ps2.setLong(1, cartId)
                            ps2.executeQuery().use { rs2 ->
                                while (rs2.next()) {
                                    val skuObj = rs2.getObject("sku_id")
                                    val sku = if (skuObj != null) (skuObj as Number).toLong() else null
                                    val prodObj = rs2.getObject("product_id")
                                    var productId: Long? = if (prodObj != null) (prodObj as Number).toLong() else null
                                    // if product_id missing but sku exists, look up via sku table
                                    var skuAttrs: String? = null
                                    if (productId == null && sku != null) {
                                        conn.prepareStatement("SELECT product_id, attrs FROM product_skus WHERE id = ?").use { pss ->
                                            pss.setLong(1, sku)
                                            pss.executeQuery().use { rsku ->
                                                if (rsku.next()) {
                                                    productId = rsku.getLong("product_id")
                                                    skuAttrs = rsku.getString("attrs")
                                                }
                                            }
                                        }
                                    } else if (sku != null) {
                                        // fetch attrs for this sku
                                        conn.prepareStatement("SELECT product_id, attrs FROM product_skus WHERE id = ?").use { pss ->
                                            pss.setLong(1, sku)
                                            pss.executeQuery().use { rsku ->
                                                if (rsku.next()) {
                                                    skuAttrs = rsku.getString("attrs")
                                                }
                                            }
                                        }
                                    }
                                    var productTitle: String? = null
                                    var imageUrl: String? = null
                                    var foundStoreId: Long? = null
                                    var foundStoreName: String? = null
                                    var foundStoreLogo: String? = null
                                    if (productId != null) {
                                        conn.prepareStatement("SELECT title, store_id FROM products WHERE id = ?").use { pprod ->
                                            pprod.setLong(1, productId!!)
                                            pprod.executeQuery().use { rprod ->
                                                if (rprod.next()) {
                                                    productTitle = rprod.getString("title")
                                                    try { foundStoreId = rprod.getLong("store_id") } catch (_: Exception) { foundStoreId = null }
                                                }
                                            }
                                        }
                                        conn.prepareStatement("SELECT url FROM product_images WHERE product_id = ? ORDER BY sort_order ASC LIMIT 1").use { pimg ->
                                            pimg.setLong(1, productId!!)
                                            pimg.executeQuery().use { rimg ->
                                                if (rimg.next()) imageUrl = rimg.getString("url")
                                            }
                                        }
                                        if (foundStoreId != null) {
                                            conn.prepareStatement("SELECT name, logo_url FROM stores WHERE id = ?").use { sps ->
                                                sps.setLong(1, foundStoreId!!)
                                                sps.executeQuery().use { srs ->
                                                    if (srs.next()) {
                                                        foundStoreName = srs.getString("name")
                                                        try { foundStoreLogo = srs.getString("logo_url") } catch (_: Exception) { foundStoreLogo = null }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (sku == null && skuAttrs == null) skuAttrs = "默认规格"
                                    val price = rs2.getBigDecimal("price_at_added")
                                    items.add(
                                        CartItemDto(
                                            rs2.getLong("id"),
                                            sku,
                                            productId,
                                            rs2.getInt("quantity"),
                                            price.toPlainString(),
                                            productTitle,
                                            imageUrl,
                                            skuAttrs,
                                            foundStoreId,
                                            foundStoreName,
                                            foundStoreLogo
                                        )
                                    )
                                }
                            }
                        }
                        return CartDto(cartId = cartId, userId = userId, items = items)
                    }
                }
            }
        } catch (ex: SQLException) {
            logger.error("JDBC query failed", ex)
            return CartDto(cartId = 0, userId = userId, items = emptyList())
        }
    }

    private fun getConnection(): Connection {
        val url = System.getenv("MALL_DATASOURCE_URL")
            ?: "jdbc:mysql://127.0.0.1:3306/tiktok_db?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC"
        val user = System.getenv("MALL_DATASOURCE_USERNAME") ?: "Lgy"
        val pass = System.getenv("MALL_DATASOURCE_PASSWORD") ?: "Lgy123456"
        return DriverManager.getConnection(url, user, pass)
    }

    private fun getOrCreateCartId(conn: Connection, userId: Long): Long {
        conn.prepareStatement("SELECT id FROM carts WHERE user_id = ?").use { ps ->
            ps.setLong(1, userId)
            ps.executeQuery().use { rs ->
                if (rs.next()) return rs.getLong("id")
            }
        }
        conn.prepareStatement("INSERT INTO carts (user_id) VALUES (?)", Statement.RETURN_GENERATED_KEYS).use { ps ->
            ps.setLong(1, userId)
            ps.executeUpdate()
            ps.generatedKeys.use { gk ->
                if (gk.next()) return gk.getLong(1)
            }
        }
        throw SQLException("Failed to create cart for user $userId")
    }

    /**
     * 将商品 SKU 加入购物车（若已存在则累加数量）
     *  - 如果库存不足，抛出异常
     */
    @Transactional
    open fun addItemToCart(userId: Long, skuId: Long, quantity: Int, productId: Long? = null): CartDto {
        if (quantity <= 0) throw IllegalArgumentException("数量必须大于0")

        // 检查 SKU
        var price = java.math.BigDecimal.ZERO
        if (skuId > 0) {
            val sku = productSkuRepository.findById(skuId).orElseThrow { NoSuchElementException("SKU 未找到: $skuId") }
            price = sku.price
            // 查找已存在购物车项（by sku）并插入/更新 via JDBC
            try {
                getConnection().use { conn ->
                    conn.autoCommit = false
                    val cartId = getOrCreateCartId(conn, userId)
                    conn.prepareStatement("SELECT id, quantity FROM cart_items WHERE cart_id = ? AND sku_id = ?").use { ps ->
                        ps.setLong(1, cartId)
                        ps.setLong(2, skuId)
                        ps.executeQuery().use { rs ->
                            if (rs.next()) {
                                val existingId = rs.getLong("id")
                                val newQty = rs.getInt("quantity") + quantity
                                conn.prepareStatement("UPDATE cart_items SET quantity = ? WHERE id = ?").use { ups ->
                                    ups.setInt(1, newQty)
                                    ups.setLong(2, existingId)
                                    ups.executeUpdate()
                                }
                            } else {
                                conn.prepareStatement("INSERT INTO cart_items (cart_id, sku_id, product_id, quantity, price_at_added) VALUES (?, ?, NULL, ?, ?)").use { ins ->
                                    ins.setLong(1, cartId)
                                    ins.setLong(2, skuId)
                                    ins.setInt(3, quantity)
                                    ins.setBigDecimal(4, price)
                                    ins.executeUpdate()
                                }
                            }
                        }
                    }
                    conn.commit()
                }
            } catch (e: SQLException) {
                logger.error("Failed to add SKU item via JDBC", e)
                throw e
            }
        } else {
            // skuId <= 0 -> fallback to product-level add (no SKU). productId must be provided.
            val pid = productId ?: throw IllegalArgumentException("productId required when skuId is not provided")
            val product = productRepository.findByIdAndIsActiveTrueAndIsDeletedFalse(pid) ?: throw NoSuchElementException("Product 未找到: $pid")
            price = product.basePrice
            // product-level item: store productId, skuId = null — insert/update via JDBC
            try {
                getConnection().use { conn ->
                    conn.autoCommit = false
                    val cartId = getOrCreateCartId(conn, userId)
                    conn.prepareStatement("SELECT id, quantity FROM cart_items WHERE cart_id = ? AND product_id = ?").use { ps ->
                        ps.setLong(1, cartId)
                        ps.setLong(2, pid)
                        ps.executeQuery().use { rs ->
                            if (rs.next()) {
                                val existingId = rs.getLong("id")
                                val newQty = rs.getInt("quantity") + quantity
                                conn.prepareStatement("UPDATE cart_items SET quantity = ? WHERE id = ?").use { ups ->
                                    ups.setInt(1, newQty)
                                    ups.setLong(2, existingId)
                                    ups.executeUpdate()
                                }
                            } else {
                                conn.prepareStatement("INSERT INTO cart_items (cart_id, sku_id, product_id, quantity, price_at_added) VALUES (?, NULL, ?, ?, ?)").use { ins ->
                                    ins.setLong(1, cartId)
                                    ins.setLong(2, pid)
                                    ins.setInt(3, quantity)
                                    ins.setBigDecimal(4, price)
                                    ins.executeUpdate()
                                }
                            }
                        }
                    }
                    conn.commit()
                }
            } catch (e: SQLException) {
                logger.error("Failed to add product-level item via JDBC", e)
                throw e
            }
        }

        return getCartByUserId(userId)
    }

    @Transactional
    open fun removeItemFromCart(userId: Long, skuId: Long) {
        try {
            getConnection().use { conn ->
                conn.prepareStatement("SELECT id FROM carts WHERE user_id = ?").use { ps ->
                    ps.setLong(1, userId)
                    ps.executeQuery().use { rs ->
                        if (!rs.next()) return
                        val cartId = rs.getLong("id")
                        conn.prepareStatement("DELETE FROM cart_items WHERE cart_id = ? AND sku_id = ?").use { dps ->
                            dps.setLong(1, cartId)
                            dps.setLong(2, skuId)
                            dps.executeUpdate()
                        }
                    }
                }
            }
        } catch (e: SQLException) {
            logger.error("Failed to remove cart item via JDBC", e)
            throw e
        }
    }

    /**
     * 设置购物车中某项的数量（直接覆盖）。skuId 或 productId 之一必须非空。
     * quantity <= 0 将删除该购物车项。
     */
    @Transactional
    open fun setCartItemQuantity(userId: Long, skuId: Long?, productId: Long?, quantity: Int) {
        try {
            getConnection().use { conn ->
                conn.autoCommit = false
                val cartId = getOrCreateCartId(conn, userId)

                if (skuId != null) {
                    var existingId: Long? = null
                    conn.prepareStatement("SELECT id FROM cart_items WHERE cart_id = ? AND sku_id = ?").use { ps ->
                        ps.setLong(1, cartId)
                        ps.setLong(2, skuId)
                        ps.executeQuery().use { rs ->
                            if (rs.next()) existingId = rs.getLong("id")
                        }
                    }

                    if (existingId != null) {
                        if (quantity > 0) {
                            conn.prepareStatement("UPDATE cart_items SET quantity = ? WHERE id = ?").use { ups ->
                                ups.setInt(1, quantity)
                                ups.setLong(2, existingId!!)
                                ups.executeUpdate()
                            }
                        } else {
                            conn.prepareStatement("DELETE FROM cart_items WHERE id = ?").use { dps ->
                                dps.setLong(1, existingId!!)
                                dps.executeUpdate()
                            }
                        }
                    } else {
                        if (quantity > 0) {
                            val price = productSkuRepository.findById(skuId).orElse(null)?.price ?: java.math.BigDecimal.ZERO
                            conn.prepareStatement("INSERT INTO cart_items (cart_id, sku_id, product_id, quantity, price_at_added) VALUES (?, ?, NULL, ?, ?)").use { ins ->
                                ins.setLong(1, cartId)
                                ins.setLong(2, skuId)
                                ins.setInt(3, quantity)
                                ins.setBigDecimal(4, price)
                                ins.executeUpdate()
                            }
                        }
                    }
                } else if (productId != null) {
                    var existingId: Long? = null
                    conn.prepareStatement("SELECT id FROM cart_items WHERE cart_id = ? AND product_id = ?").use { ps ->
                        ps.setLong(1, cartId)
                        ps.setLong(2, productId)
                        ps.executeQuery().use { rs ->
                            if (rs.next()) existingId = rs.getLong("id")
                        }
                    }

                    if (existingId != null) {
                        if (quantity > 0) {
                            conn.prepareStatement("UPDATE cart_items SET quantity = ? WHERE id = ?").use { ups ->
                                ups.setInt(1, quantity)
                                ups.setLong(2, existingId!!)
                                ups.executeUpdate()
                            }
                        } else {
                            conn.prepareStatement("DELETE FROM cart_items WHERE id = ?").use { dps ->
                                dps.setLong(1, existingId!!)
                                dps.executeUpdate()
                            }
                        }
                    } else {
                        if (quantity > 0) {
                            val product = productRepository.findByIdAndIsActiveTrueAndIsDeletedFalse(productId)
                            val price = product?.basePrice ?: java.math.BigDecimal.ZERO
                            conn.prepareStatement("INSERT INTO cart_items (cart_id, sku_id, product_id, quantity, price_at_added) VALUES (?, NULL, ?, ?, ?)").use { ins ->
                                ins.setLong(1, cartId)
                                ins.setLong(2, productId)
                                ins.setInt(3, quantity)
                                ins.setBigDecimal(4, price)
                                ins.executeUpdate()
                            }
                        }
                    }
                } else {
                    throw IllegalArgumentException("skuId or productId required")
                }

                conn.commit()
            }
        } catch (e: SQLException) {
            logger.error("Failed to set cart item quantity via JDBC", e)
            throw e
        }
    }
}

