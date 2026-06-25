package com.tiktok.mall.service

import com.tiktok.mall.entity.*
import com.tiktok.mall.repository.*
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.*

/**
 * 订单服务：包含创建订单（购物车结算或立即购买）
 */
@Service
open class OrderService @Autowired constructor(
    private val cartRepository: CartRepository,
    private val cartItemRepository: CartItemRepository,
    private val productSkuRepository: ProductSkuRepository,
    private val productRepository: com.tiktok.mall.repository.ProductRepository,
    private val productImageRepository: com.tiktok.mall.repository.ProductImageRepository,
    val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository,
    private val orderMerchantRepository: OrderMerchantRepository,
    private val paymentRepository: PaymentRepository,
    private val addressRepository: com.tiktok.mall.repository.AddressRepository,
    private val storeRepository: com.tiktok.mall.repository.StoreRepository,
    private val refundRequestRepository: RefundRequestRepository,
    private val refundItemRepository: RefundItemRepository,
    private val refundAutoApproveJobRepository: RefundAutoApproveJobRepository,
    private val productReviewRepository: com.tiktok.mall.repository.ProductReviewRepository,
    private val couponService: CouponService,
    private val userCouponRepository: UserCouponRepository
) {
    companion object {
        const val ORDER_EXPIRE_MINUTES = 30
        const val AUTO_APPROVE_DAYS = 7L  // 7天自动同意
    }

    /**
     * 根据商品ID和订单ID获取评价ID
     */
    private fun getReviewIdByProductAndOrder(productId: Long, orderId: Long): Long? {
        return productReviewRepository.findByProductIdAndOrderId(productId, orderId)?.id
    }

    private val logger = LoggerFactory.getLogger(OrderService::class.java)

    init {
        logger.info("=== OrderService init block START ===")
        logger.info("orderRepository is: $orderRepository")
        logger.info("orderRepository class: ${orderRepository?.javaClass?.name}")
        if (orderRepository == null) {
            logger.error("!!! orderRepository is NULL !!!")
        }
        logger.info("=== OrderService init block END ===")
    }

    // 订单项类型枚举
    enum class ItemType {
        SKU,      // 有规格商品，使用 skuId
        PRODUCT   // 无规格商品，使用 productId
    }

    // 创建订单项的请求数据类
    // skuId: SKU ID（仅 ItemType.SKU 时使用）
    // productId: 商品 ID（仅 ItemType.PRODUCT 时使用）
    // itemType: 标识是 SKU 商品还是无规格商品
    data class CreateItem(val skuId: Long?, val productId: Long?, val quantity: Int, val itemType: ItemType)

    data class CreateOrderResult(val orderId: Long, val orderNo: String, val expireAt: LocalDateTime)

    private fun genOrderNo(): String {
        return UUID.randomUUID().toString().replace("-", "").take(24)
    }

    /**
     * 计算订单过期时间
     */
    private fun calculateExpireAt(): LocalDateTime {
        return LocalDateTime.now().plusMinutes(ORDER_EXPIRE_MINUTES.toLong())
    }

    /**
     * 构建收货地址文本
     */
    private fun buildAddressText(address: com.tiktok.mall.entity.Address): String {
        val parts = mutableListOf<String>()
        address.province?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        address.city?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        address.district?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        address.address?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        return parts.joinToString("")
    }

    /**
     * 从购物车创建订单（只处理选中的商品）
     */
    @Transactional
    open fun createOrderFromCart(
        userId: Long,
        selectedItems: List<CreateItem>,
        shippingAddressId: Long?,
        paymentMethod: String?,
        remark: String?,
        couponId: Long? = null
    ): CreateOrderResult {
        if (selectedItems.isEmpty()) throw IllegalArgumentException("没有选择商品")

        // 获取收货地址快照
        var recipient: String? = null
        var phone: String? = null
        var addressText: String? = null
        var postalCode: String? = null

        if (shippingAddressId != null) {
            val address = addressRepository.findById(shippingAddressId).orElse(null)
            if (address != null) {
                recipient = address.recipient
                phone = address.phone
                addressText = buildAddressText(address)
                postalCode = address.postalCode
            }
        }

        // 获取购物车中选中的商品项
        val cart = cartRepository.findByUserId(userId) ?: throw NoSuchElementException("购物车为空")
        val allCartItems = cartItemRepository.findByCartId(cart.id)
        if (allCartItems.isEmpty()) throw IllegalStateException("购物车没有商品")

        // 前端传递的 ID 列表（可能是 skuId 或 productId）
        val selectedSkuIds = selectedItems.mapNotNull { it.skuId }.filter { it > 0 }.toSet()
        val selectedProductIds = selectedItems.mapNotNull { it.productId }.filter { it > 0 }.toSet()
        logger.info("createOrderFromCart - 前端传递的selectedItems: ${selectedItems.map { "skuId=${it.skuId}, productId=${it.productId}, quantity=${it.quantity}" }}")
        logger.info("createOrderFromCart - 用户购物车中的所有项: ${allCartItems.map { "cartItemId=${it.id}, skuId=${it.skuId}, productId=${it.productId}" }}")

        // 过滤出选中的购物车项（匹配 skuId 或 productId）
        val cartItemsToProcess = allCartItems.filter { cartItem ->
            val matchesSku = cartItem.skuId != null && cartItem.skuId in selectedSkuIds
            val matchesProduct = cartItem.productId != null && cartItem.productId in selectedProductIds
            val matches = matchesSku || matchesProduct
            if (!matches) {
                logger.debug("购物车项 ${cartItem.id} (skuId=${cartItem.skuId}, productId=${cartItem.productId}) 不匹配任何选中的ID")
            }
            matches
        }
        logger.info("createOrderFromCart - 匹配的购物车项: ${cartItemsToProcess.map { "id=${it.id}, skuId=${it.skuId}, productId=${it.productId}" }}")
        if (cartItemsToProcess.isEmpty()) throw IllegalStateException("选中的商品不在购物车中: selectedSkuIds=$selectedSkuIds, selectedProductIds=$selectedProductIds")

        // 计算总价（使用前端传递的 itemType 明确判断是 SKU 商品还是无规格商品）
        var total = BigDecimal.ZERO
        for (selectedItem in selectedItems) {
            val skuId = selectedItem.skuId
            val productId = selectedItem.productId
            val itemType = selectedItem.itemType

            val price = when (itemType) {
                ItemType.SKU -> {
                    if (skuId == null || skuId <= 0) {
                        throw IllegalArgumentException("SKU商品缺少有效的 skuId")
                    }
                    val sku = productSkuRepository.findById(skuId).orElse(null)
                    if (sku != null) {
                        sku.price
                    } else {
                        throw NoSuchElementException("SKU未找到: $skuId")
                    }
                }

                ItemType.PRODUCT -> {
                    if (productId == null || productId <= 0) {
                        throw IllegalArgumentException("商品缺少有效的 productId")
                    }
                    val product = productRepository.findById(productId).orElse(null)
                    if (product != null) {
                        product.basePrice
                    } else {
                        throw NoSuchElementException("商品未找到: $productId")
                    }
                }
            }
            total = total.add(price.multiply(BigDecimal(selectedItem.quantity)))
        }

        // 处理优惠券
        var couponDiscountAmount = BigDecimal.ZERO
        var appliedCouponId: Long? = null
        if (couponId != null && couponId > 0) {
            try {
                // 使用CouponService计算实际折扣金额（区分满减券和折扣券）
                // 注意：couponId 实际上是 UserCoupon.id
                val discountResult = couponService.calculateDiscount(couponId, total)
                if (discountResult != null) {
                    couponDiscountAmount = discountResult.discountAmount
                    appliedCouponId = couponId
                    // 优惠后金额不能为负
                    if (couponDiscountAmount > total) {
                        couponDiscountAmount = total
                    }
                    logger.info("购物车结算-应用优惠券: userCouponId=$couponId, discount=$couponDiscountAmount (满减券直接减免, 折扣券按比例计算)")
                }
            } catch (e: Exception) {
                logger.warn("优惠券处理失败: ${e.message}")
            }
        }

        val orderNo = genOrderNo()
        val expireAt = calculateExpireAt()
        val order = orderRepository.save(Order(
            orderNo = orderNo,
            userId = userId,
            totalAmount = total,
            paidAmount = BigDecimal.ZERO,
            status = "PENDING",
            paymentMethod = paymentMethod,
            shippingAddressId = shippingAddressId,
            remark = remark,
            shippingFee = BigDecimal.ZERO,
            shippingRecipient = recipient,
            shippingPhone = phone,
            shippingAddressText = addressText,
            shippingPostalCode = postalCode,
            storeId = null,
            couponId = appliedCouponId,
            couponDiscount = couponDiscountAmount,
            expireAt = expireAt
        ))

        // 冻结优惠券（订单创建时预留）
        if (appliedCouponId != null) {
            try {
                // 前端传递的是 UserCoupon.id，直接查询用户优惠券记录
                val userCoupon = userCouponRepository.findById(appliedCouponId).orElse(null)
                if (userCoupon != null && userCoupon.userId == userId) {
                    couponService.freezeCoupon(userCoupon.id, order.id)
                    logger.info("订单创建成功，优惠券已冻结: userCouponId=$appliedCouponId, orderId=${order.id}")
                } else {
                    logger.warn("未找到对应的用户优惠券记录: userCouponId=$appliedCouponId, userId=$userId")
                }
            } catch (e: Exception) {
                logger.warn("冻结优惠券失败: ${e.message}")
            }
        }

        // 按商家分组计算每个商家的商品小计
        val merchantSubtotals = mutableMapOf<Long, MutableList<Pair<OrderItem, BigDecimal>>>()

        // 创建订单项（使用前端传递的 itemType 明确判断是 SKU 商品还是无规格商品）
        for (selectedItem in selectedItems) {
            val skuId = selectedItem.skuId
            val productId = selectedItem.productId
            val itemType = selectedItem.itemType

            logger.info("处理订单项: skuId=$skuId, productId=$productId, itemType=$itemType")

            when (itemType) {
                ItemType.SKU -> {
                    // 情况1：有SKU的商品 - 使用 skuId 查找 SKU 表
                    if (skuId == null || skuId <= 0) {
                        throw IllegalArgumentException("SKU商品缺少有效的 skuId")
                    }
                    val foundSku = productSkuRepository.findById(skuId).orElse(null)

                    if (foundSku != null) {
                        val actualProductId = foundSku.productId
                        val unitPrice = foundSku.price
                        val qty = selectedItem.quantity
                        val totalPrice = unitPrice.multiply(BigDecimal(qty))
                        logger.info("创建订单项（SKU商品）: skuId=$skuId, productId=$actualProductId")

                        // 获取商品信息以获取店铺ID
                        val product = productRepository.findById(actualProductId).orElse(null)
                        val storeId = product?.storeId ?: throw NoSuchElementException("商品未找到店铺信息: $actualProductId")

                        val orderItem = OrderItem(
                            orderId = order.id,
                            skuId = foundSku.id,
                            productId = actualProductId,
                            storeId = storeId,
                            productTitle = product?.title,
                            productImage = null,
                            skuAttrs = foundSku.attrs,
                            quantity = qty,
                            unitPrice = unitPrice,
                            totalPrice = totalPrice,
                            shippingStatus = ItemShippingStatus.PENDING,
                            refundStatus = ItemRefundStatus.NONE
                        )
                        val savedOrderItem = orderItemRepository.save(orderItem)

                        // 记录商家小计
                        merchantSubtotals.getOrPut(storeId) { mutableListOf() }.add(Pair(savedOrderItem, totalPrice))
                    } else {
                        throw NoSuchElementException("SKU未找到: $skuId")
                    }
                }

                ItemType.PRODUCT -> {
                    // 情况2：无规格商品 - 使用 productId 查找商品表
                    if (productId == null || productId <= 0) {
                        throw IllegalArgumentException("商品缺少有效的 productId")
                    }
                    val product = productRepository.findById(productId).orElse(null)
                    if (product != null) {
                        val unitPrice = product.basePrice
                        val qty = selectedItem.quantity
                        val totalPrice = unitPrice.multiply(BigDecimal(qty))
                        logger.info("创建订单项（商品）: productId=$productId")

                        val storeId = product.storeId

                        val orderItem = OrderItem(
                            orderId = order.id,
                            skuId = null,
                            productId = product.id,
                            storeId = storeId,
                            productTitle = product.title,
                            productImage = null,
                            skuAttrs = null,
                            quantity = qty,
                            unitPrice = unitPrice,
                            totalPrice = totalPrice,
                            shippingStatus = ItemShippingStatus.PENDING,
                            refundStatus = ItemRefundStatus.NONE
                        )
                        val savedOrderItem = orderItemRepository.save(orderItem)

                        // 记录商家小计
                        merchantSubtotals.getOrPut(storeId) { mutableListOf() }.add(Pair(savedOrderItem, totalPrice))
                    } else {
                        throw NoSuchElementException("商品未找到: $productId")
                    }
                }
            }
        }

        // 创建 order_merchants 记录
        for ((storeId, items) in merchantSubtotals) {
            val subtotal = items.sumOf { it.second.toDouble() }.toBigDecimal()
            val store = storeRepository.findById(storeId).orElse(null)

            val orderMerchant = OrderMerchant(
                orderId = order.id,
                storeId = storeId,
                subtotal = subtotal,
                shippingFee = BigDecimal.ZERO,
                status = OrderMerchantStatus.PENDING,
                refundStatus = MerchantRefundStatus.NONE
            )
            orderMerchantRepository.save(orderMerchant)

            logger.info("创建订单-商家关联: orderId=${order.id}, storeId=$storeId, storeName=${store?.name}, subtotal=$subtotal")
        }

        // 创建支付记录（INIT）
        paymentRepository.save(Payment(orderId = order.id, amount = total, status = "INIT"))

        // 只清除购物车中已结算的选中商品项
        cartItemRepository.deleteAll(cartItemsToProcess)

        return CreateOrderResult(orderId = order.id, orderNo = orderNo, expireAt = expireAt)
    }

    /**
     * 立即购买（单个 SKU）
     */
    @Transactional
    open fun createImmediateOrder(userId: Long, items: List<CreateItem>, shippingAddressId: Long?, paymentMethod: String?, remark: String?, couponId: Long? = null): CreateOrderResult {
        if (items.isEmpty()) throw IllegalArgumentException("没有购买项")

        // 获取收货地址快照
        var recipient: String? = null
        var phone: String? = null
        var addressText: String? = null
        var postalCode: String? = null

        if (shippingAddressId != null) {
            val address = addressRepository.findById(shippingAddressId).orElse(null)
            if (address != null) {
                recipient = address.recipient
                phone = address.phone
                addressText = buildAddressText(address)
                postalCode = address.postalCode
            }
        }

        // 计算总价（根据 itemType 判断是 SKU 还是商品）
        var total = BigDecimal.ZERO
        for (item in items) {
            when (item.itemType) {
                ItemType.SKU -> {
                    val sku = productSkuRepository.findById(item.skuId ?: throw IllegalArgumentException("SKU商品缺少 skuId"))
                        .orElseThrow { NoSuchElementException("SKU 未找到: ${item.skuId}") }
                    total = total.add(sku.price.multiply(BigDecimal(item.quantity)))
                }
                ItemType.PRODUCT -> {
                    val product = productRepository.findById(item.productId ?: throw IllegalArgumentException("商品缺少 productId"))
                        .orElseThrow { NoSuchElementException("商品未找到: ${item.productId}") }
                    total = total.add(product.basePrice.multiply(BigDecimal(item.quantity)))
                }
            }
        }

        // 处理优惠券
        var couponDiscountAmount = BigDecimal.ZERO
        var appliedCouponId: Long? = null
        if (couponId != null && couponId > 0) {
            try {
                // 使用CouponService计算实际折扣金额（区分满减券和折扣券）
                val discountResult = couponService.calculateDiscount(couponId, total)
                if (discountResult != null) {
                    couponDiscountAmount = discountResult.discountAmount
                    appliedCouponId = couponId
                    if (couponDiscountAmount > total) {
                        couponDiscountAmount = total
                    }
                    logger.info("立即购买-应用优惠券: couponId=$couponId, discount=$couponDiscountAmount (满减券直接减免, 折扣券按比例计算)")
                }
            } catch (e: Exception) {
                logger.warn("立即购买-优惠券处理失败: ${e.message}")
            }
        }

        val orderNo = genOrderNo()
        val expireAt = calculateExpireAt()
        val order = orderRepository.save(Order(
            orderNo = orderNo,
            userId = userId,
            totalAmount = total,
            paidAmount = BigDecimal.ZERO,
            status = "PENDING",
            paymentMethod = paymentMethod,
            shippingAddressId = shippingAddressId,
            remark = remark,
            shippingFee = BigDecimal.ZERO,
            shippingRecipient = recipient,
            shippingPhone = phone,
            shippingAddressText = addressText,
            shippingPostalCode = postalCode,
            storeId = null,
            couponId = appliedCouponId,
            couponDiscount = couponDiscountAmount,
            expireAt = expireAt
        ))

        // 冻结优惠券（订单创建时预留）
        if (appliedCouponId != null) {
            try {
                // 前端传递的是 UserCoupon.id，直接查询用户优惠券记录
                val userCoupon = userCouponRepository.findById(appliedCouponId).orElse(null)
                if (userCoupon != null && userCoupon.userId == userId) {
                    couponService.freezeCoupon(userCoupon.id, order.id)
                    logger.info("立即购买-订单创建成功，优惠券已冻结: userCouponId=$appliedCouponId, orderId=${order.id}")
                } else {
                    logger.warn("立即购买-未找到对应的用户优惠券记录: userCouponId=$appliedCouponId, userId=$userId")
                }
            } catch (e: Exception) {
                logger.warn("立即购买-冻结优惠券失败: ${e.message}")
            }
        }

        // 按商家分组计算每个商家的商品小计
        val merchantSubtotals = mutableMapOf<Long, MutableList<Pair<OrderItem, BigDecimal>>>()

        // 创建订单项
        for (item in items) {
            when (item.itemType) {
                ItemType.SKU -> {
                    val sku = productSkuRepository.findById(item.skuId ?: throw IllegalArgumentException("SKU商品缺少 skuId"))
                        .orElseThrow { NoSuchElementException("SKU 未找到: ${item.skuId}") }
                    val productId = sku.productId
                    val unitPrice = sku.price
                    val qty = item.quantity
                    val totalPrice = unitPrice.multiply(BigDecimal(qty))

                    // 获取商品信息以获取店铺ID
                    val product = productRepository.findById(productId).orElse(null)
                    val storeId = product?.storeId ?: throw NoSuchElementException("商品未找到店铺信息: $productId")

                    val orderItem = OrderItem(
                        orderId = order.id,
                        skuId = item.skuId,
                        productId = productId,
                        storeId = storeId,
                        productTitle = product?.title,
                        productImage = null,
                        skuAttrs = sku.attrs,
                        quantity = qty,
                        unitPrice = unitPrice,
                        totalPrice = totalPrice,
                        shippingStatus = ItemShippingStatus.PENDING,
                        refundStatus = ItemRefundStatus.NONE
                    )
                    val savedOrderItem = orderItemRepository.save(orderItem)

                    // 记录商家小计
                    merchantSubtotals.getOrPut(storeId) { mutableListOf() }.add(Pair(savedOrderItem, totalPrice))
                }
                ItemType.PRODUCT -> {
                    val product = productRepository.findById(item.productId ?: throw IllegalArgumentException("商品缺少 productId"))
                        .orElseThrow { NoSuchElementException("商品未找到: ${item.productId}") }
                    val unitPrice = product.basePrice
                    val qty = item.quantity
                    val totalPrice = unitPrice.multiply(BigDecimal(qty))

                    val storeId = product.storeId

                    val orderItem = OrderItem(
                        orderId = order.id,
                        skuId = null,
                        productId = product.id,
                        storeId = storeId,
                        productTitle = product.title,
                        productImage = null,
                        skuAttrs = null,
                        quantity = qty,
                        unitPrice = unitPrice,
                        totalPrice = totalPrice,
                        shippingStatus = ItemShippingStatus.PENDING,
                        refundStatus = ItemRefundStatus.NONE
                    )
                    val savedOrderItem = orderItemRepository.save(orderItem)

                    // 记录商家小计
                    merchantSubtotals.getOrPut(storeId) { mutableListOf() }.add(Pair(savedOrderItem, totalPrice))
                }
            }
        }

        // 创建 order_merchants 记录
        for ((storeId, itemsList) in merchantSubtotals) {
            val subtotal = itemsList.sumOf { it.second.toDouble() }.toBigDecimal()
            val store = storeRepository.findById(storeId).orElse(null)

            val orderMerchant = OrderMerchant(
                orderId = order.id,
                storeId = storeId,
                subtotal = subtotal,
                shippingFee = BigDecimal.ZERO,
                status = OrderMerchantStatus.PENDING,
                refundStatus = MerchantRefundStatus.NONE
            )
            orderMerchantRepository.save(orderMerchant)

            logger.info("创建订单-商家关联: orderId=${order.id}, storeId=$storeId, storeName=${store?.name}, subtotal=$subtotal")
        }

        paymentRepository.save(Payment(orderId = order.id, amount = total, status = "INIT"))

        return CreateOrderResult(orderId = order.id, orderNo = orderNo, expireAt = expireAt)
    }

    /**
     * 查询订单详情（含订单项和商品详情）
     * 返回包含店铺名称、商品图片等完整信息
     */
    fun getOrderDetail(orderId: Long): Map<String, Any?> {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        val items = orderItemRepository.findByOrderId(orderId)

        // 获取订单的店铺信息
        val storeId = order.storeId
        val storeName = if (storeId != null) {
            storeRepository.findById(storeId).orElse(null)?.name
        } else {
            // 如果订单没有storeId，尝试从订单项中获取第一个店铺ID
            if (items.isNotEmpty()) {
                val firstProduct = productRepository.findById(items.first().productId).orElse(null)
                if (firstProduct != null) {
                    storeRepository.findById(firstProduct.storeId).orElse(null)?.name
                } else null
            } else null
        }

        // 获取订单项的商品详情
        val enrichedItems = items.mapIndexed { index, item ->
            val product = productRepository.findById(item.productId).orElse(null)
            val sku = if (item.skuId != null) productSkuRepository.findById(item.skuId).orElse(null) else null

            logger.info("getOrderDetail - 订单项[$index]: id=${item.id}, productId=${item.productId}, skuId=${item.skuId}")

            // 获取商品图片（第一张图片）
            val productImage = if (product != null) {
                val images = productImageRepository.findByProductIdOrderBySortOrderAsc(product.id)
                if (images.isNotEmpty()) images.first().url else null
            } else null

            // 获取SKU属性（如果有）
            val skuAttrs = sku?.attrs

            val productName = product?.title ?: item.productId.toString()
            logger.info("getOrderDetail - 商品名称: productId=${item.productId}, title=${product?.title}")

            mapOf(
                "id" to item.id,
                "orderId" to item.orderId,
                "skuId" to item.skuId,
                "productId" to item.productId,
                "storeId" to item.storeId,
                "productTitle" to item.productTitle,
                "productImage" to item.productImage,
                "skuAttrs" to item.skuAttrs,
                "quantity" to item.quantity,
                "unitPrice" to item.unitPrice.toString(),
                "totalPrice" to item.totalPrice.toString(),
                "productName" to productName,
                "productImageUrl" to productImage,
                "skuAttrs" to skuAttrs,
                "storeName" to storeName,
                // 发货状态
                "shippingStatus" to item.shippingStatus,
                "shippedAt" to item.shippedAt?.toString(),
                "deliveredAt" to item.deliveredAt?.toString(),
                // 评价状态
                "reviewed" to item.reviewed,
                "reviewId" to (if (item.reviewed) getReviewIdByProductAndOrder(item.productId, orderId) else null),
                "trackingCompany" to item.trackingCompany,
                "trackingNumber" to item.trackingNumber,
                // 退款状态
                "refundStatus" to item.refundStatus,
                "refundRequestId" to item.refundRequestId,
                "createdAt" to item.createdAt.toString()
            )
        }

        logger.info("getOrderDetail - 返回的订单项数量: ${enrichedItems.size}")
        enrichedItems.forEachIndexed { index, item ->
            logger.info("getOrderDetail - 返回项[$index]: productId=${item["productId"]}, productName=${item["productName"]}")
        }

        // 获取 order_merchants 的退款信息
        val orderMerchants = orderMerchantRepository.findByOrderId(orderId)
        val merchantRefundInfo = orderMerchants.map { om ->
            mapOf(
                "id" to om.id,
                "storeId" to om.storeId,
                "subtotal" to om.subtotal.toString(),
                "refundStatus" to om.refundStatus.name,
                "totalRefundAmount" to om.totalRefundAmount.toString(),
                "pendingRefundAmount" to om.pendingRefundAmount.toString()
            )
        }

        // 计算实际支付金额（总价减去优惠券）
        val couponDiscount = order.couponDiscount ?: BigDecimal.ZERO
        val actualPayAmount = order.totalAmount.subtract(couponDiscount)

        return mapOf(
            "id" to order.id,
            "orderNo" to order.orderNo,
            "userId" to order.userId,
            "totalAmount" to order.totalAmount.toString(),
            "couponDiscount" to couponDiscount.toString(),
            "actualPayAmount" to actualPayAmount.toString(),
            "paidAmount" to order.paidAmount.toString(),
            "status" to order.status,
            "orderType" to order.orderType,
            "paymentMethod" to order.paymentMethod,
            "shippingAddressId" to order.shippingAddressId,
            "remark" to order.remark,
            "shippingFee" to order.shippingFee.toString(),
            "shippingRecipient" to order.shippingRecipient,
            "shippingPhone" to order.shippingPhone,
            "shippingAddressText" to order.shippingAddressText,
            "shippingPostalCode" to order.shippingPostalCode,
            "storeId" to order.storeId,
            "storeName" to storeName,
            "couponId" to order.couponId,
            "expireAt" to order.expireAt?.toString(),
            "alipayTradeNo" to order.alipayTradeNo,
            "createdAt" to order.createdAt.toString(),
            "updatedAt" to order.updatedAt.toString(),
            "items" to enrichedItems,
            "orderMerchants" to merchantRefundInfo
        )
    }

    /**
     * 更新订单状态
     * 注意：只有有效的状态转换才被允许
     */
    @Transactional
    open fun updateOrderStatus(orderId: Long, status: String): Order {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        
        // 如果目标状态是 EXPIRED，只能从 PENDING 状态转换
        if (status == "EXPIRED" && order.status != "PENDING") {
            logger.warn("updateOrderStatus: orderId=$orderId, 状态不是PENDING，无法设置为过期，当前状态=${order.status}")
            return order
        }
        
        // 如果目标状态是 CANCELLED，只能从 PENDING 状态转换
        if (status == "CANCELLED" && order.status != "PENDING") {
            logger.warn("updateOrderStatus: orderId=$orderId, 状态不是PENDING，无法取消，当前状态=${order.status}")
            return order
        }
        
        logger.info("updateOrderStatus: orderId=$orderId, 旧状态=${order.status}, 新状态=$status")
        order.status = status
        order.updatedAt = LocalDateTime.now()
        val savedOrder = orderRepository.save(order)
        logger.info("updateOrderStatus: orderId=$orderId, 状态已更新为 ${savedOrder.status}")
        return savedOrder
    }

    /**
     * 订单过期处理（同时更新订单状态并恢复优惠券）
     * @param orderId 订单ID
     * @return 过期处理的优惠券数量
     */
    @Transactional
    open fun expireOrder(orderId: Long): Int {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }

        // 只有待支付订单才能过期
        if (order.status != "PENDING") {
            logger.warn("订单 ${order.orderNo} 状态不是PENDING，无法设置为过期")
            return 0
        }

        // 更新订单状态为已过期
        val updatedOrder = order.copy(status = "EXPIRED", updatedAt = LocalDateTime.now())
        orderRepository.save(updatedOrder)

        // 恢复优惠券（如果有使用的话）
        var restoredCount = 0
        if (order.couponId != null) {
            try {
                restoredCount = couponService.restoreCouponByOrderId(orderId)
                logger.info("订单 ${order.orderNo} 过期，优惠券已恢复: couponId=${order.couponId}, restoredCount=$restoredCount")
            } catch (e: Exception) {
                logger.warn("订单 ${order.orderNo} 恢复优惠券失败: ${e.message}")
            }
        }

        logger.info("订单 ${order.orderNo} 已过期，状态更新为 EXPIRED")
        return restoredCount
    }

    /**
     * 恢复订单使用的优惠券（不改变订单状态）
     * 用于前端主动调用恢复优惠券
     * @param orderId 订单ID
     * @return 恢复的优惠券数量
     */
    @Transactional
    open fun restoreCoupon(orderId: Long): Int {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }

        var restoredCount = 0
        if (order.couponId != null) {
            try {
                restoredCount = couponService.restoreCouponByOrderId(orderId)
                logger.info("订单 ${order.orderNo} 优惠券已恢复: couponId=${order.couponId}, restoredCount=$restoredCount")
            } catch (e: Exception) {
                logger.warn("订单 ${order.orderNo} 恢复优惠券失败: ${e.message}")
            }
        }
        return restoredCount
    }

    /**
     * 更新订单支付宝交易号
     */
    @Transactional
    open fun updateAlipayTradeNo(orderId: Long, tradeNo: String): Order {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        return orderRepository.save(order.copy(alipayTradeNo = tradeNo, updatedAt = LocalDateTime.now()))
    }

    /**
     * 检查订单是否已过期
     */
    fun isOrderExpired(orderId: Long): Boolean {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        return order.expireAt?.isBefore(LocalDateTime.now()) ?: false
    }

    /**
     * 获取用户订单列表（按时间倒序）
     * 包含店铺名称、商品图片等完整信息
     */
    @Transactional(readOnly = true)
    open fun getUserOrders(userId: Long, status: String?): List<Map<String, Any?>> {
        logger.info("getUserOrders called: userId=$userId, orderRepository=$orderRepository")
        if (orderRepository == null) {
            logger.error("CRITICAL: orderRepository is NULL in getUserOrders!")
            throw IllegalStateException("orderRepository is not initialized")
        }

        val orders = if (status != null) {
            orderRepository.findByUserId(userId).filter { it.status == status }
        } else {
            orderRepository.findByUserId(userId)
        }
        // 按创建时间倒序排列
        val sortedOrders = orders.sortedByDescending { it.createdAt }

        return sortedOrders.map { order ->
            val items = orderItemRepository.findByOrderId(order.id)

            // 获取订单的店铺信息
            val storeId = order.storeId
            val storeName = if (storeId != null) {
                storeRepository.findById(storeId).orElse(null)?.name
            } else {
                // 如果订单没有storeId，尝试从订单项中获取第一个店铺ID
                if (items.isNotEmpty()) {
                    val firstProduct = productRepository.findById(items.first().productId).orElse(null)
                    if (firstProduct != null) {
                        storeRepository.findById(firstProduct.storeId).orElse(null)?.name
                    } else null
                } else null
            }

            // 获取订单项的商品详情
            val enrichedItems = items.map { item ->
                val product = productRepository.findById(item.productId).orElse(null)
                val sku = if (item.skuId != null) productSkuRepository.findById(item.skuId).orElse(null) else null

                // 获取商品图片（第一张图片）
                val productImage = if (product != null) {
                    val images = productImageRepository.findByProductIdOrderBySortOrderAsc(product.id)
                    if (images.isNotEmpty()) images.first().url else null
                } else null

                // 获取SKU属性（如果有）
                val skuAttrs = sku?.attrs

                mapOf(
                    "id" to item.id,
                    "orderId" to item.orderId,
                    "skuId" to item.skuId,
                    "productId" to item.productId,
                    "storeId" to item.storeId,
                    "productTitle" to item.productTitle,
                    "productImage" to item.productImage,
                    "skuAttrs" to item.skuAttrs,
                    "quantity" to item.quantity,
                    "unitPrice" to item.unitPrice.toString(),
                    "totalPrice" to item.totalPrice.toString(),
                    "productName" to (product?.title ?: item.productId.toString()),
                    "productImageUrl" to productImage,
                    "skuAttrs" to skuAttrs,
                    "storeName" to storeName,
                    // 发货状态
                    "shippingStatus" to item.shippingStatus,
                    "shippedAt" to item.shippedAt?.toString(),
                    "deliveredAt" to item.deliveredAt?.toString(),
                    "trackingCompany" to item.trackingCompany,
                    "trackingNumber" to item.trackingNumber,
                    // 退款状态
                    "refundStatus" to item.refundStatus,
                    "refundRequestId" to item.refundRequestId,
                    "createdAt" to item.createdAt.toString()
                )
            }

            val displayStatus = calculateOrderDisplayStatus(order, items)
            val couponDiscount = order.couponDiscount ?: BigDecimal.ZERO
            val actualPayAmount = order.totalAmount.subtract(couponDiscount)

            mapOf(
                "id" to order.id,
                "orderNo" to order.orderNo,
                "userId" to order.userId,
                "totalAmount" to order.totalAmount.toString(),
                "couponDiscount" to couponDiscount.toString(),
                "actualPayAmount" to actualPayAmount.toString(),
                "paidAmount" to order.paidAmount.toString(),
                "status" to displayStatus,
                "displayStatus" to displayStatus,  // 添加 displayStatus 字段供前端使用
                "originalStatus" to order.status,  // 保留原始状态
                "orderType" to order.orderType,
                "paymentMethod" to order.paymentMethod,
                "shippingAddressId" to order.shippingAddressId,
                "remark" to order.remark,
                "shippingFee" to order.shippingFee.toString(),
                "shippingRecipient" to order.shippingRecipient,
                "shippingPhone" to order.shippingPhone,
                "shippingAddressText" to order.shippingAddressText,
                "shippingPostalCode" to order.shippingPostalCode,
                "storeId" to order.storeId,
                "storeName" to storeName,
                "expireAt" to order.expireAt?.toString(),
                "alipayTradeNo" to order.alipayTradeNo,
                "createdAt" to order.createdAt.toString(),
                "updatedAt" to order.updatedAt.toString(),
                "items" to enrichedItems
            )
        }
    }

    /**
     * 取消订单
     */
    @Transactional
    open fun cancelOrder(orderId: Long) {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        if (order.status != "PENDING") {
            throw IllegalStateException("只能取消待支付的订单")
        }
        
        // 直接修改订单状态
        order.status = "CANCELLED"
        order.updatedAt = LocalDateTime.now()
        orderRepository.save(order)
        logger.info("订单 ${order.orderNo} (id=$orderId) 状态已更新为 CANCELLED")
        
        // 恢复冻结的优惠券（如果有使用的话）
        if (order.couponId != null) {
            try {
                couponService.unfreezeCouponByOrderId(orderId)
                logger.info("订单 ${order.orderNo} 取消，优惠券已解冻恢复: couponId=${order.couponId}")
            } catch (e: Exception) {
                logger.warn("订单 ${order.orderNo} 解冻优惠券失败: ${e.message}")
            }
        }
    }

    /**
     * 确认支付成功（将冻结的优惠券标记为已使用）
     * @param orderId 订单ID
     * @return 确认的优惠券数量
     */
    @Transactional
    open fun confirmPayment(orderId: Long): Int {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }

        // 确认使用冻结的优惠券
        if (order.couponId != null) {
            try {
                val confirmed = couponService.confirmCouponUsed(orderId)
                logger.info("订单 ${order.orderNo} 支付成功，优惠券已确认使用: couponId=${order.couponId}, confirmed=$confirmed")
                return confirmed
            } catch (e: Exception) {
                logger.warn("订单 ${order.orderNo} 确认优惠券失败: ${e.message}")
            }
        }
        return 0
    }

    /**
     * 确认收货
     */
    @Transactional
    open fun confirmReceive(orderId: Long) {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        val now = LocalDateTime.now()

        // 获取所有商品，过滤掉已退款的商品
        val items = orderItemRepository.findByOrderId(orderId)
        if (items.isEmpty()) {
            throw IllegalStateException("订单商品不存在")
        }

        // 仅非退款商品参与收货判断
        val nonRefundItems = items.filter {
            it.refundStatus != ItemRefundStatus.REQUESTED &&
            it.refundStatus != ItemRefundStatus.APPROVED &&
            it.refundStatus != ItemRefundStatus.REFUNDED
        }

        if (nonRefundItems.isEmpty()) {
            throw IllegalStateException("所有商品都在退款中，无法确认收货")
        }

        val allDeliverable = nonRefundItems.all {
            it.shippingStatus == ItemShippingStatus.DELIVERED || it.shippingStatus == ItemShippingStatus.RECEIVED
        }
        if (!allDeliverable) {
            throw IllegalStateException("只能确认已送达的订单")
        }

        // 将仍为 DELIVERED 的非退款商品置为 RECEIVED
        nonRefundItems.filter { it.shippingStatus == ItemShippingStatus.DELIVERED }.forEach { item ->
            item.shippingStatus = ItemShippingStatus.RECEIVED
            item.deliveredAt = now
            item.updatedAt = now
            orderItemRepository.save(item)
        }

        // 更新订单状态为已完成
        orderRepository.save(order.copy(status = "COMPLETED", updatedAt = now))
    }

    /**
     * 单个商品确认收货
     * @param orderId 订单ID
     * @param orderItemId 订单项ID
     */
    @Transactional
    open fun confirmReceiveItem(orderId: Long, orderItemId: Long) {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        val orderItem = orderItemRepository.findById(orderItemId).orElseThrow { NoSuchElementException("订单项不存在") }

        // 验证订单项属于该订单
        if (orderItem.orderId != orderId) {
            throw IllegalArgumentException("订单项不属于该订单")
        }

        // 检查商品发货状态：必须是 DELIVERED 才能确认收货
        if (orderItem.shippingStatus != ItemShippingStatus.DELIVERED) {
            throw IllegalStateException("该商品${orderItem.shippingStatus.displayName}，无法确认收货")
        }

        // 更新订单项的 shipping_status 为 RECEIVED
        orderItem.shippingStatus = ItemShippingStatus.RECEIVED
        orderItem.deliveredAt = LocalDateTime.now()
        orderItem.updatedAt = LocalDateTime.now()
        orderItemRepository.save(orderItem)

        // 增加对应商品的销量
        val product = productRepository.findById(orderItem.productId).orElse(null)
        if (product != null) {
            product.sales = (product.sales ?: 0) + orderItem.quantity
            product.updatedAt = LocalDateTime.now()
            productRepository.save(product)
            logger.info("商品 ${product.id} 销量增加 ${orderItem.quantity}，当前销量: ${product.sales}")
        }

        // 检查同一订单下所有非退款商品是否都已收货/送达，以此决定订单状态
        // 退款中的商品不应参与订单完成状态的判断
        val allItems = orderItemRepository.findByOrderId(orderId)
        val nonRefundItems = allItems.filter {
            it.refundStatus != ItemRefundStatus.REQUESTED &&
            it.refundStatus != ItemRefundStatus.APPROVED &&
            it.refundStatus != ItemRefundStatus.REFUNDED
        }

        if (nonRefundItems.isEmpty()) {
            // 所有商品都在退款中，不更新订单为已完成
            logger.info("订单 $orderId 所有商品都在退款中，保持当前订单状态")
            return
        }

        // 所有非退款商品都已收货/送达 -> 订单完成
        val allNonRefundReceived = nonRefundItems.all {
            it.shippingStatus == ItemShippingStatus.RECEIVED ||
            it.shippingStatus == ItemShippingStatus.DELIVERED
        }

        if (allNonRefundReceived) {
            orderRepository.save(order.copy(status = "COMPLETED", updatedAt = LocalDateTime.now()))
            logger.info("订单 $orderId 所有非退款商品都已收货，订单状态更新为 COMPLETED")
        }
    }

    /**
     * 定时任务：检查并更新过期订单状态
     * 每5分钟执行一次
     */
    @Scheduled(fixedRate = 300000)
    @Transactional
    open fun checkAndUpdateExpiredOrders() {
        logger.info("开始检查过期订单...")
        val now = LocalDateTime.now()

        // 查找所有过期且状态为待支付的订单
        val expiredOrders = orderRepository.findAll().filter { order ->
            order.status == "PENDING" &&
            order.expireAt?.let { expireAt -> expireAt.isBefore(now) } == true
        }

        if (expiredOrders.isNotEmpty()) {
            logger.info("发现 ${expiredOrders.size} 个过期订单，将状态更新为 EXPIRED")
            expiredOrders.forEach { order ->
                val updatedOrder = order.copy(status = "EXPIRED", updatedAt = now)
                orderRepository.save(updatedOrder)

                // 恢复优惠券（如果有使用的话）
                if (order.couponId != null) {
                    try {
                        couponService.restoreCouponByOrderId(order.id)
                        logger.info("订单 ${order.orderNo} 过期，优惠券已恢复: couponId=${order.couponId}")
                    } catch (e: Exception) {
                        logger.warn("订单 ${order.orderNo} 恢复优惠券失败: ${e.message}")
                    }
                }

                logger.info("订单 ${order.orderNo} 已过期，状态更新为 EXPIRED")
            }
        } else {
            logger.debug("没有发现过期订单")
        }
    }

    /**
     * 定时任务：检查并执行到期的自动批准退款任务
     * 每5分钟执行一次
     */
    @Scheduled(fixedRate = 300000)
    @Transactional
    open fun executeAutoApproveJobs() {
        logger.info("开始检查自动批准退款任务...")
        val now = LocalDateTime.now()

        // 查找所有已到期且状态为PENDING的任务
        val pendingJobs = refundAutoApproveJobRepository.findByStatusAndScheduledAtBefore(
            status = AutoApproveJobStatus.PENDING,
            scheduledAt = now
        )
        logger.info("发现 ${pendingJobs.size} 个待执行的自动批准任务")

        for (job in pendingJobs) {
            try {
                executeAutoApprove(job)
            } catch (e: Exception) {
                logger.error("执行自动批准任务失败: jobId=${job.id}, refundRequestId=${job.refundRequestId}", e)
                // 更新任务状态为失败
                refundAutoApproveJobRepository.save(job.copy(
                    status = AutoApproveJobStatus.FAILED,
                    errorMessage = e.message
                ))
            }
        }
    }

    /**
     * 执行单个自动批准任务
     */
    private fun executeAutoApprove(job: RefundAutoApproveJob) {
        val refundRequestId = job.refundRequestId
        logger.info("执行自动批准任务: jobId=${job.id}, refundRequestId=$refundRequestId")

        // 获取退款申请
        val refundRequest = refundRequestRepository.findById(refundRequestId)
            .orElseThrow { NoSuchElementException("退款申请不存在: $refundRequestId") }

        // 验证状态（只有待处理的退款才能自动批准）
        if (refundRequest.status != RefundStatus.PENDING) {
            logger.info("退款申请状态不是PENDING，跳过自动批准: refundRequestId=$refundRequestId, status=${refundRequest.status}")
            // 更新任务状态为已完成
            refundAutoApproveJobRepository.save(job.copy(
                status = AutoApproveJobStatus.EXECUTED,
                executedAt = LocalDateTime.now()
            ))
            return
        }

        val now = LocalDateTime.now()

        // 更新退款申请状态为自动批准
        val updatedRefund = refundRequest.copy(
            status = RefundStatus.AUTO_APPROVED,
            autoApproved = 1,
            autoApprovedAt = now,
            reviewedAt = now,
            updatedAt = now
        )
        refundRequestRepository.save(updatedRefund)

        // 更新关联的退款商品明细状态为已批准
        val refundItems = refundItemRepository.findByRefundRequestId(refundRequestId)
        for (item in refundItems) {
            refundItemRepository.save(item.copy(
                refundStatus = RefundItemStatus.APPROVED,
                reviewedAt = now
            ))
        }

        // 更新订单项的退款状态
        val orderItems = orderItemRepository.findByOrderId(refundRequest.orderId)
        for (orderItem in orderItems) {
            if (orderItem.refundStatus == ItemRefundStatus.REQUESTED) {
                orderItemRepository.save(orderItem.copy(
                    refundStatus = ItemRefundStatus.APPROVED
                ))
            }
        }

        // 更新 order_merchants 表的退款状态
        updateOrderMerchantsForApproved(refundRequest.orderId, refundRequest.amount)

        // 检查是否所有商品都已批准退款，更新订单状态
        checkAndUpdateOrderRefundStatus(refundRequest.orderId)

        // 更新任务状态为已完成
        refundAutoApproveJobRepository.save(job.copy(
            status = AutoApproveJobStatus.EXECUTED,
            executedAt = now
        ))

        logger.info("自动批准退款成功: refundRequestId=$refundRequestId, amount=${refundRequest.amount}")
    }

    // ==================== 退款相关方法 ====================

    /**
     * 退款商品请求（内部使用）
     */
    data class RefundItemRequest(
        val orderItemId: Long,
        val quantity: Int  // 退款数量
    )

    /**
     * 用户申请退款（支持多商品部分退款）
     * @param orderId 订单ID
     * @param userId 用户ID（用于验证订单归属）
     * @param reason 退款原因
     * @param amount 退款金额（可选，后端自动计算）
     * @param refundScope 退款范围（FULL=整单退款, PARTIAL=部分退款）
     * @param items 退款商品列表（可选，为空表示整单退款）
     * @return 退款申请对象
     */
    @Transactional
    open fun applyRefund(
        orderId: Long,
        userId: Long,
        reason: String?,
        amount: java.math.BigDecimal? = null,
        refundScope: com.tiktok.mall.entity.RefundScope = com.tiktok.mall.entity.RefundScope.FULL,
        items: List<RefundItemRequest>? = null
    ): RefundRequest {
        // 验证订单存在且属于该用户
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }

        if (order.userId != userId) {
            throw IllegalStateException("只能申请自己订单的退款")
        }

        // 检查是否有进行中的退款申请（PENDING 或 PROCESSING）
        // 查询所有退款申请，找到第一个进行中的
        val allRefunds = refundRequestRepository.findAllByOrderId(orderId)
        val existingRefund = allRefunds.find { 
            it.status == RefundStatus.PENDING || it.status == RefundStatus.PROCESSING 
        }

        // 判断是整单退款还是部分退款
        val isFullRefund = items.isNullOrEmpty() || refundScope == com.tiktok.mall.entity.RefundScope.FULL

        // 如果有已有的退款申请且状态为 PENDING，尝试添加到现有申请
        if (existingRefund != null) {
            
            if (isFullRefund) {
                // 整单退款时已有退款申请，抛出异常
                throw IllegalStateException("该订单有待处理的退款申请，请勿重复提交整单退款")
            } else {
                // 部分退款：添加到已有退款申请
                return addItemsToExistingRefund(existingRefund, order, userId, reason, items!!)
            }
        }

        // 没有进行中的退款申请，检查是否有 COMPLETED 的退款
        val completedRefund = allRefunds.find { it.status == RefundStatus.COMPLETED }
        
        // 获取订单的所有订单项，用于判断是否还能退款
        val orderItemsForCheck = orderItemRepository.findByOrderId(orderId)
        if (orderItemsForCheck.isEmpty()) {
            throw IllegalStateException("订单中没有商品")
        }

        // 整单退款时，如果之前的退款已完成，需要检查是否还有商品可以退款
        if (completedRefund != null && isFullRefund) {
            // 检查是否有商品可以退款（状态为 NONE）
            val refundableItems = orderItemsForCheck.filter { it.refundStatus == ItemRefundStatus.NONE }
            if (refundableItems.isEmpty()) {
                throw IllegalStateException("该订单的所有商品都已退款完成，无法再次申请")
            }
            // 还有商品可以退款，允许创建新的整单退款申请
        } else if (completedRefund != null && !isFullRefund) {
            // 部分退款时，如果之前的退款已完成，需要检查是否有商品可以退款
            val refundableItems = orderItemsForCheck.filter { it.refundStatus == ItemRefundStatus.NONE }
            if (refundableItems.isEmpty()) {
                throw IllegalStateException("该订单的所有商品都已退款完成，无法再次申请")
            }
        }

        // 没有进行中的退款申请，检查订单状态
        if (order.status !in listOf("PENDING_SHIPPED", "SHIPPED", "DELIVERED", "REFUND_PENDING")) {
            throw IllegalStateException("当前订单状态不支持退款申请")
        }

        // 获取订单的所有订单项
        val orderItems = orderItemRepository.findByOrderId(orderId)
        if (orderItems.isEmpty()) {
            throw IllegalStateException("订单中没有商品")
        }

        if (isFullRefund) {
            // 整单退款
            return applyFullRefund(order, userId, reason)
        } else {
            // 部分退款（多商品）
            return applyPartialRefund(order, userId, reason, items!!)
        }
    }

    /**
     * 整单退款
     */
    private fun applyFullRefund(
        order: com.tiktok.mall.entity.Order,
        userId: Long,
        reason: String?
    ): RefundRequest {
        val orderId = order.id

        // 检查是否有进行中的退款申请（PENDING 或 PROCESSING）
        val allRefunds = refundRequestRepository.findAllByOrderId(orderId)
        val existingRefund = allRefunds.find { 
            it.status == RefundStatus.PENDING || it.status == RefundStatus.PROCESSING 
        }
        if (existingRefund != null) {
            throw IllegalStateException("该订单有待处理的退款申请，请勿重复提交")
        }

        // 检查是否有被拒绝的订单项（已拒绝的商品不能再次申请退款）
        val orderItems = orderItemRepository.findByOrderId(orderId)
        val rejectedItems = orderItems.filter { it.refundStatus == ItemRefundStatus.REJECTED }
        if (rejectedItems.isNotEmpty()) {
            val rejectedProductTitles = rejectedItems.mapNotNull { it.productTitle }.joinToString("、")
            throw IllegalStateException("以下商品退款申请已被拒绝，无法再次申请：$rejectedProductTitles")
        }

        // 创建退款申请
        val refundRequest = RefundRequest(
            orderId = orderId,
            userId = userId,
            amount = order.paidAmount,
            refundScope = com.tiktok.mall.entity.RefundScope.FULL,
            reason = reason,
            status = RefundStatus.PENDING,
            needReturn = 1
        )

        val savedRefund = refundRequestRepository.save(refundRequest)

        // 更新所有订单项的退款状态
        for (orderItem in orderItemRepository.findByOrderId(orderId)) {
            orderItemRepository.save(orderItem.copy(
                refundStatus = ItemRefundStatus.REQUESTED,
                refundRequestId = savedRefund.id,
                refundQuantity = orderItem.quantity
            ))
        }

        // 更新订单状态为退款中
        orderRepository.save(order.copy(status = "REFUND_PENDING", updatedAt = LocalDateTime.now()))

        // 更新 order_merchants 表的待退款金额
        updateOrderMerchantsForRefund(orderId, order.paidAmount)

        // 创建7天后自动批准任务
        createAutoApproveJob(savedRefund.id)

        logger.info("整单退款申请创建成功: orderId=$orderId, refundId=${savedRefund.id}, amount=${order.paidAmount}")
        return savedRefund
    }

    /**
     * 添加商品到已有的退款申请
     * 当订单已有退款申请（状态为PENDING或PROCESSING）时，可以继续添加新商品
     */
    private fun addItemsToExistingRefund(
        existingRefund: RefundRequest,
        order: com.tiktok.mall.entity.Order,
        userId: Long,
        reason: String?,
        items: List<RefundItemRequest>
    ): RefundRequest {
        val orderId = order.id
        val existingRefundId = existingRefund.id

        logger.info("添加商品到已有退款申请: orderId=$orderId, refundId=$existingRefundId, 新增商品数=${items.size}")

        // 获取所有订单项
        val orderItems = orderItemRepository.findByOrderId(orderId)
        val orderItemMap = orderItems.associateBy { it.id }

        // 获取已有的退款商品明细
        val existingRefundItems = refundItemRepository.findByRefundRequestId(existingRefundId)
        val existingRefundItemIds = existingRefundItems.map { it.orderItemId }.toSet()

        // 验证并计算新增退款金额
        var additionalRefundAmount = java.math.BigDecimal.ZERO
        val newRefundItems = mutableListOf<com.tiktok.mall.entity.RefundItem>()
        val itemsToUpdate = mutableListOf<com.tiktok.mall.entity.OrderItem>()

        for (item in items) {
            val orderItem = orderItemMap[item.orderItemId]
                ?: throw NoSuchElementException("订单项不存在: ${item.orderItemId}")

            // 验证数量
            val refundQty = item.quantity.coerceAtLeast(1).coerceAtMost(orderItem.quantity)
            val currentRefundQty = orderItem.refundQuantity ?: 0
            if (currentRefundQty + refundQty > orderItem.quantity) {
                throw IllegalStateException("退款数量超过商品可退款数量: ${orderItem.productTitle}")
            }

            // 验证商品退款状态：只有 NONE 状态可以申请退款（已拒绝的不能再次申请）
            if (orderItem.refundStatus != ItemRefundStatus.NONE) {
                if (orderItem.refundStatus == ItemRefundStatus.REJECTED) {
                    throw IllegalStateException("该商品退款申请已被拒绝，无法再次申请: ${orderItem.productTitle}")
                } else if (orderItem.refundStatus == ItemRefundStatus.REQUESTED && existingRefundItemIds.contains(orderItem.id)) {
                    // 已经在当前退款申请中
                    continue
                } else {
                    throw IllegalStateException("该商品已在退款流程中: ${orderItem.productTitle}")
                }
            }

            // 计算小计
            val unitPrice = orderItem.unitPrice
            val subtotal = unitPrice.multiply(java.math.BigDecimal(refundQty))

            additionalRefundAmount = additionalRefundAmount.add(subtotal)

            // 创建退款商品明细
            val itemStoreId = orderItem.storeId ?: throw IllegalStateException("订单项缺少店铺ID: ${orderItem.id}")
            newRefundItems.add(com.tiktok.mall.entity.RefundItem(
                refundRequestId = existingRefundId,
                orderItemId = orderItem.id,
                storeId = itemStoreId,
                productId = orderItem.productId,
                skuId = orderItem.skuId,
                productTitle = orderItem.productTitle,
                skuAttrs = orderItem.skuAttrs,
                quantity = refundQty,
                unitPrice = unitPrice,
                subtotal = subtotal,
                refundStatus = RefundItemStatus.PENDING
            ))

            // 标记订单项待更新
            itemsToUpdate.add(orderItem)
        }

        if (newRefundItems.isEmpty()) {
            throw IllegalStateException("没有新增任何退款商品，可能都已在此退款申请中")
        }

        // 保存新的退款商品明细
        for (refundItem in newRefundItems) {
            refundItemRepository.save(refundItem)
        }

        // 更新订单项的退款状态
        for (orderItem in itemsToUpdate) {
            val refundQty = items.find { it.orderItemId == orderItem.id }?.quantity?.coerceAtLeast(1) ?: 1
            val currentRefundQty = orderItem.refundQuantity ?: 0
            orderItemRepository.save(orderItem.copy(
                refundStatus = ItemRefundStatus.REQUESTED,
                refundRequestId = existingRefundId,
                refundQuantity = currentRefundQty + refundQty
            ))
        }

        // 更新退款申请的总金额
        val newTotalAmount = existingRefund.amount.add(additionalRefundAmount)
        val updatedRefund = existingRefund.copy(
            amount = newTotalAmount,
            reason = reason ?: existingRefund.reason,
            updatedAt = LocalDateTime.now()
        )
        val savedRefund = refundRequestRepository.save(updatedRefund)

        // 更新 order_merchants 表的待退款金额（累加）
        updateOrderMerchantsForRefund(orderId, additionalRefundAmount, isAddingToExisting = true)

        logger.info("成功添加商品到退款申请: orderId=$orderId, refundId=$existingRefundId, 新增金额=$additionalRefundAmount, 新总额=$newTotalAmount")
        return savedRefund
    }

    /**
     * 部分退款（多商品）
     */
    private fun applyPartialRefund(
        order: com.tiktok.mall.entity.Order,
        userId: Long,
        reason: String?,
        items: List<RefundItemRequest>
    ): RefundRequest {
        val orderId = order.id

        if (items.isEmpty()) {
            throw IllegalArgumentException("部分退款必须选择至少一个商品")
        }

        // 获取所有订单项
        val orderItems = orderItemRepository.findByOrderId(orderId)
        val orderItemMap = orderItems.associateBy { it.id }

        // 验证并计算退款金额
        var totalRefundAmount = java.math.BigDecimal.ZERO
        val refundItems = mutableListOf<com.tiktok.mall.entity.RefundItem>()

        for (item in items) {
            val orderItem = orderItemMap[item.orderItemId]
                ?: throw NoSuchElementException("订单项不存在: ${item.orderItemId}")

            // 验证数量
            val refundQty = item.quantity.coerceAtLeast(1).coerceAtMost(orderItem.quantity)
            if (orderItem.refundQuantity + refundQty > orderItem.quantity) {
                throw IllegalStateException("退款数量超过商品可退款数量: ${orderItem.productTitle}")
            }

            // 验证商品退款状态：只有 NONE 状态可以申请退款（已拒绝的不能再次申请）
            if (orderItem.refundStatus != ItemRefundStatus.NONE) {
                throw IllegalStateException("该商品${if (orderItem.refundStatus == ItemRefundStatus.REJECTED) "退款申请已被拒绝，无法再次申请" else "已在退款流程中"}: ${orderItem.productTitle}")
            }

            // 计算小计
            val unitPrice = orderItem.unitPrice
            val subtotal = unitPrice.multiply(java.math.BigDecimal(refundQty))

            totalRefundAmount = totalRefundAmount.add(subtotal)

            // 创建退款商品明细
            val itemStoreId = orderItem.storeId ?: throw IllegalStateException("订单项缺少店铺ID: ${orderItem.id}")
            refundItems.add(com.tiktok.mall.entity.RefundItem(
                refundRequestId = 0,  // 稍后设置
                orderItemId = orderItem.id,
                storeId = itemStoreId,
                productId = orderItem.productId,
                skuId = orderItem.skuId,
                productTitle = orderItem.productTitle,
                skuAttrs = orderItem.skuAttrs,
                quantity = refundQty,
                unitPrice = unitPrice,
                subtotal = subtotal,
                refundStatus = RefundItemStatus.PENDING
            ))
        }

        // 创建退款申请
        val refundRequest = RefundRequest(
            orderId = orderId,
            userId = userId,
            amount = totalRefundAmount,
            refundScope = com.tiktok.mall.entity.RefundScope.PARTIAL,
            reason = reason,
            status = RefundStatus.PENDING,
            needReturn = 1
        )

        val savedRefund = refundRequestRepository.save(refundRequest)

        // 创建退款商品明细记录
        for (refundItem in refundItems) {
            refundItemRepository.save(refundItem.copy(refundRequestId = savedRefund.id))
        }

            // 更新订单项的退款状态
            for (item in items) {
                val orderItem = orderItemMap[item.orderItemId]!!

                orderItemRepository.save(orderItem.copy(
                    refundStatus = ItemRefundStatus.REQUESTED,
                    refundRequestId = savedRefund.id,
                    refundQuantity = item.quantity.coerceAtLeast(1)
                ))
            }

        // 更新订单状态
        checkAndUpdateOrderRefundStatus(orderId)

        // 更新 order_merchants 表的待退款金额
        updateOrderMerchantsForRefund(orderId, totalRefundAmount)

        // 创建7天后自动批准任务
        createAutoApproveJob(savedRefund.id)

        logger.info("部分退款申请创建成功: orderId=$orderId, refundId=${savedRefund.id}, amount=$totalRefundAmount, itemCount=${items.size}")
        return savedRefund
    }

    /**
     * 检查并更新订单退款状态（部分退款场景）
     */
    private fun checkAndUpdateOrderRefundStatus(orderId: Long) {
        val order = orderRepository.findById(orderId).orElse(null) ?: return
        val items = orderItemRepository.findByOrderId(orderId)

        // 检查是否有商品在退款中、已退款或已拒绝
        val refundingOrRefunded = items.filter { it.refundStatus in listOf(
            ItemRefundStatus.REQUESTED,
            ItemRefundStatus.APPROVED,
            ItemRefundStatus.REFUNDED
        )}
        val allRefunded = items.all { it.refundStatus == ItemRefundStatus.REFUNDED }
        val allRejected = items.all { it.refundStatus == ItemRefundStatus.REJECTED }

        // 检查是否存在未申请退款的商品
        val nonRefundItems = items.filter { it.refundStatus == ItemRefundStatus.NONE }

        when {
            allRefunded -> {
                // 所有商品都已退款，更新订单状态为已退款
                orderRepository.save(order.copy(status = "REFUNDED", updatedAt = LocalDateTime.now()))
                logger.info("订单所有商品都已退款，订单状态更新为 REFUNDED: orderId=$orderId")
            }
            refundingOrRefunded.isNotEmpty() && nonRefundItems.isEmpty() -> {
                // 所有商品都在退款中，更新订单状态为退款中
                if (order.status != "REFUND_PENDING") {
                    orderRepository.save(order.copy(status = "REFUND_PENDING", updatedAt = LocalDateTime.now()))
                    logger.info("订单所有商品都在退款中，订单状态更新为 REFUND_PENDING: orderId=$orderId")
                }
            }
            refundingOrRefunded.isNotEmpty() && nonRefundItems.isNotEmpty() -> {
                // 部分商品在退款中，但有商品没有申请退款
                // 保持原始订单状态，不更新为 REFUND_PENDING
                val originalStatus = when {
                    order.status == "SHIPPED" -> "SHIPPED"
                    order.status == "DELIVERED" -> "DELIVERED"
                    else -> "PENDING_SHIPPED"
                }
                if (order.status != originalStatus) {
                    orderRepository.save(order.copy(status = originalStatus, updatedAt = LocalDateTime.now()))
                    logger.info("部分商品退款中但有商品未申请退款，订单状态保持为 $originalStatus: orderId=$orderId")
                }
            }
            allRejected -> {
                // 所有商品都被拒绝，恢复原状态
                val originalStatus = when {
                    order.status == "SHIPPED" -> "SHIPPED"
                    else -> "PENDING_SHIPPED"
                }
                orderRepository.save(order.copy(status = originalStatus, updatedAt = LocalDateTime.now()))
                logger.info("订单所有商品都被拒绝退款，订单状态恢复为 $originalStatus: orderId=$orderId")
            }
        }
    }

    /**
     * 计算订单的显示状态
     * 根据退款商品的实际状态综合判断
     * @param order 订单
     * @param items 订单项列表
     * @return 计算后的订单状态
     */
    internal fun calculateOrderDisplayStatus(order: Order, items: List<OrderItem>): String {
        // 关键：如果订单状态是 EXPIRED（已过期），必须直接返回过期状态
        // 不能因为商品发货状态或其他逻辑而改变过期订单的状态
        if (order.status == "EXPIRED") {
            return "EXPIRED"
        }
        
        // 获取所有退款申请
        val allRefunds = refundRequestRepository.findAllByOrderId(order.id)
        
        // 优先查找进行中的退款申请
        val activeRefund = allRefunds.find { 
            it.status == RefundStatus.PENDING || it.status == RefundStatus.PROCESSING 
        }
        
        // 如果没有进行中的退款，查找已完成的退款
        val completedRefund = allRefunds.find { it.status == RefundStatus.COMPLETED }
        
        // 如果订单状态不是退款相关，检查是否有被拒绝的退款申请
        if (order.status != "REFUND_PENDING") {
            // 检查是否有退款相关的订单项（状态为REJECTED）
            val rejectedItems = items.filter { it.refundStatus == ItemRefundStatus.REJECTED }
            if (rejectedItems.isNotEmpty()) {
                // 检查是否有进行中的退款申请
                if (activeRefund != null) {
                    val calculatedRefundStatus = calculateRefundStatus(activeRefund.id)
                    if (calculatedRefundStatus == RefundStatus.REJECTED) {
                        // 全部拒绝，恢复原状态并添加提示
                        return when {
                            order.status == "SHIPPED" -> "SHIPPED(退款全部被拒绝)"
                            order.status == "DELIVERED" -> "DELIVERED(退款全部被拒绝)"
                            else -> "PENDING_SHIPPED(退款全部被拒绝)"
                        }
                    }
                } else if (completedRefund != null) {
                    // 检查已完成的退款状态
                    val calculatedRefundStatus = calculateRefundStatus(completedRefund.id)
                    if (calculatedRefundStatus == RefundStatus.REJECTED) {
                        return when {
                            order.status == "SHIPPED" -> "SHIPPED(退款全部被拒绝)"
                            order.status == "DELIVERED" -> "DELIVERED(退款全部被拒绝)"
                            else -> "PENDING_SHIPPED(退款全部被拒绝)"
                        }
                    }
                }
            }
            return order.status
        }

        // 检查是否有退款相关的订单项
        val refundingItems = items.filter { it.refundStatus in listOf(
            ItemRefundStatus.REQUESTED,
            ItemRefundStatus.APPROVED,
            ItemRefundStatus.REFUNDED
        ) }

        if (refundingItems.isEmpty()) {
            return order.status
        }

        // 关键判断：有商品没有申请过退款，保持原始订单状态，不显示部分退款状态
        val nonRefundItems = items.filter { it.refundStatus == ItemRefundStatus.NONE }
        if (nonRefundItems.isNotEmpty()) {
            return order.status
        }

        // 检查退款申请的状态
        val refundRequest = activeRefund ?: completedRefund
        if (refundRequest == null) {
            return order.status
        }

        // 根据退款商品的状态计算整体状态
        val calculatedRefundStatus = calculateRefundStatus(refundRequest.id)

        return when (calculatedRefundStatus) {
            RefundStatus.APPROVED -> "REFUNDED"  // 全部同意，显示已退款
            RefundStatus.PARTIAL_COMPLETED -> "PARTIAL_REFUND_COMPLETED"  // 部分同意部分拒绝
            RefundStatus.REJECTED -> {
                // 全部拒绝，恢复原状态并添加提示
                val originalStatus = when {
                    order.status == "SHIPPED" -> "SHIPPED(退款全部被拒绝)"
                    order.status == "DELIVERED" -> "DELIVERED(退款全部被拒绝)"
                    else -> "PENDING_SHIPPED(退款全部被拒绝)"
                }
                originalStatus
            }
            RefundStatus.PROCESSING -> "REFUND_PENDING"  // 还有待处理
            else -> order.status
        }
    }

    /**
     * 获取订单详情（含计算后的显示状态）
     * 返回包含店铺名称、商品图片等完整信息
     */
    fun getOrderDetailWithCalculatedStatus(orderId: Long): Map<String, Any?> {
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        val items = orderItemRepository.findByOrderId(orderId)

        // 计算显示状态
        val displayStatus = calculateOrderDisplayStatus(order, items)

        // 获取订单的店铺信息
        val storeId = order.storeId
        val storeName = if (storeId != null) {
            storeRepository.findById(storeId).orElse(null)?.name
        } else {
            // 如果订单没有storeId，尝试从订单项中获取第一个店铺ID
            if (items.isNotEmpty()) {
                val firstProduct = productRepository.findById(items.first().productId).orElse(null)
                if (firstProduct != null) {
                    storeRepository.findById(firstProduct.storeId).orElse(null)?.name
                } else null
            } else null
        }

        // 获取订单项的商品详情
        val enrichedItems = items.mapIndexed { index, item ->
            val product = productRepository.findById(item.productId).orElse(null)
            val sku = if (item.skuId != null) productSkuRepository.findById(item.skuId).orElse(null) else null

            logger.info("getOrderDetail - 订单项[$index]: id=${item.id}, productId=${item.productId}, skuId=${item.skuId}")

            // 获取商品图片（第一张图片）
            val productImage = if (product != null) {
                val images = productImageRepository.findByProductIdOrderBySortOrderAsc(product.id)
                if (images.isNotEmpty()) images.first().url else null
            } else null

            // 获取SKU属性（如果有）
            val skuAttrs = sku?.attrs

            val productName = product?.title ?: item.productId.toString()
            logger.info("getOrderDetail - 商品名称: productId=${item.productId}, title=${product?.title}")

            mapOf(
                "id" to item.id,
                "orderId" to item.orderId,
                "skuId" to item.skuId,
                "productId" to item.productId,
                "storeId" to item.storeId,
                "productTitle" to item.productTitle,
                "productImage" to item.productImage,
                "skuAttrs" to item.skuAttrs,
                "quantity" to item.quantity,
                "unitPrice" to item.unitPrice.toString(),
                "totalPrice" to item.totalPrice.toString(),
                "productName" to productName,
                "productImageUrl" to productImage,
                "skuAttrs" to skuAttrs,
                "storeName" to storeName,
                // 发货状态
                "shippingStatus" to item.shippingStatus,
                "shippedAt" to item.shippedAt?.toString(),
                "deliveredAt" to item.deliveredAt?.toString(),
                // 评价状态
                "reviewed" to item.reviewed,
                "reviewId" to (if (item.reviewed) getReviewIdByProductAndOrder(item.productId, orderId) else null),
                "trackingCompany" to item.trackingCompany,
                "trackingNumber" to item.trackingNumber,
                // 退款状态
                "refundStatus" to item.refundStatus,
                "refundRequestId" to item.refundRequestId,
                "createdAt" to item.createdAt.toString()
            )
        }

        logger.info("getOrderDetail - 返回的订单项数量: ${enrichedItems.size}")
        enrichedItems.forEachIndexed { index, item ->
            logger.info("getOrderDetail - 返回项[$index]: productId=${item["productId"]}, productName=${item["productName"]}")
        }

        // 获取 order_merchants 的退款信息
        val orderMerchants = orderMerchantRepository.findByOrderId(orderId)
        val merchantRefundInfo = orderMerchants.map { om ->
            mapOf(
                "id" to om.id,
                "storeId" to om.storeId,
                "subtotal" to om.subtotal.toString(),
                "refundStatus" to om.refundStatus.name,
                "totalRefundAmount" to om.totalRefundAmount.toString(),
                "pendingRefundAmount" to om.pendingRefundAmount.toString()
            )
        }

        val couponDiscount = order.couponDiscount ?: BigDecimal.ZERO
        val actualPayAmount = order.totalAmount.subtract(couponDiscount)

        return mapOf(
            "id" to order.id,
            "orderNo" to order.orderNo,
            "userId" to order.userId,
            "totalAmount" to order.totalAmount.toString(),
            "couponDiscount" to couponDiscount.toString(),
            "actualPayAmount" to actualPayAmount.toString(),
            "paidAmount" to order.paidAmount.toString(),
            "status" to displayStatus,
            "displayStatus" to displayStatus,  // 添加 displayStatus 字段供前端使用
            "originalStatus" to order.status,  // 保留原始状态供参考
            "orderType" to order.orderType,
            "paymentMethod" to order.paymentMethod,
            "shippingAddressId" to order.shippingAddressId,
            "remark" to order.remark,
            "shippingFee" to order.shippingFee.toString(),
            "shippingRecipient" to order.shippingRecipient,
            "shippingPhone" to order.shippingPhone,
            "shippingAddressText" to order.shippingAddressText,
            "shippingPostalCode" to order.shippingPostalCode,
            "storeId" to order.storeId,
            "storeName" to storeName,
            "couponId" to order.couponId,
            "expireAt" to order.expireAt?.toString(),
            "alipayTradeNo" to order.alipayTradeNo,
            "createdAt" to order.createdAt.toString(),
            "updatedAt" to order.updatedAt.toString(),
            "items" to enrichedItems,
            "orderMerchants" to merchantRefundInfo
        )
    }

    /**
     * 创建7天后自动批准任务
     * @param refundRequestId 退款申请ID
     */
    private fun createAutoApproveJob(refundRequestId: Long) {
        val scheduledAt = LocalDateTime.now().plusDays(AUTO_APPROVE_DAYS)

        // 更新退款申请的截止时间
        val refundRequest = refundRequestRepository.findById(refundRequestId).orElse(null)
        if (refundRequest != null) {
            refundRequest.deadline = scheduledAt
            refundRequestRepository.save(refundRequest)
            logger.info("更新退款申请截止时间: refundRequestId=$refundRequestId, deadline=$scheduledAt")
        }

        // 创建自动批准任务
        val autoApproveJob = RefundAutoApproveJob(
            refundRequestId = refundRequestId,
            scheduledAt = scheduledAt,
            status = AutoApproveJobStatus.PENDING
        )
        refundAutoApproveJobRepository.save(autoApproveJob)
        logger.info("创建退款自动批准任务: refundRequestId=$refundRequestId, scheduledAt=$scheduledAt")
    }

    /**
     * 取消退款自动批准任务
     * 当商家在7天内主动处理退款时，调用此方法取消自动同意任务
     * @param refundRequestId 退款申请ID
     */
    private fun cancelAutoApproveJob(refundRequestId: Long) {
        val autoJob = refundAutoApproveJobRepository.findByRefundRequestId(refundRequestId)
        if (autoJob != null && autoJob.status == AutoApproveJobStatus.PENDING) {
            // 删除自动批准任务
            refundAutoApproveJobRepository.deleteByRefundRequestId(refundRequestId)
            logger.info("已取消退款自动批准任务: refundRequestId=$refundRequestId")
        }
    }

    /**
     * 商家同意退款
     * @param refundRequestId 退款申请ID
     * @param reviewedBy 审批人ID（商家管理员）
     * @return 更新后的退款申请
     */
    @Transactional
    open fun approveRefund(refundRequestId: Long, reviewedBy: Long): RefundRequest {
        val refundRequest = refundRequestRepository.findById(refundRequestId)
            .orElseThrow { NoSuchElementException("退款申请不存在") }

        if (refundRequest.status != RefundStatus.PENDING) {
            throw IllegalStateException("只有待审批的退款申请可以同意")
        }

        val now = LocalDateTime.now()

        // 更新退款申请状态
        val approvedRefund = refundRequest.copy(
            status = RefundStatus.APPROVED,
            reviewedBy = reviewedBy,
            reviewedAt = now,
            updatedAt = now
        )
        val savedRefund = refundRequestRepository.save(approvedRefund)

        // 取消自动批准任务（商家已主动处理）
        cancelAutoApproveJob(refundRequestId)

        // 更新关联的退款商品明细状态为已批准
        val refundItems = refundItemRepository.findByRefundRequestId(refundRequestId)
        for (item in refundItems) {
            // 只更新状态为 PENDING 的退款项（避免重复处理）
            if (item.refundStatus == RefundItemStatus.PENDING) {
                refundItemRepository.save(item.copy(
                    refundStatus = RefundItemStatus.APPROVED,
                    reviewedAt = now
                ))
            }
        }

        // 获取当前退款申请关联的所有订单项，只更新本次审批的订单项
        // 注意：使用 refundItems 中已更新的退款项来关联对应的订单项
        val processedOrderItemIds = refundItems
            .filter { it.refundStatus == RefundItemStatus.APPROVED }
            .map { it.orderItemId }
        
        val orderItems = orderItemRepository.findByOrderId(refundRequest.orderId)
        for (orderItem in orderItems) {
            // 只更新本次审批的订单项（通过 orderItemId 匹配）
            if (orderItem.id in processedOrderItemIds && orderItem.refundStatus == ItemRefundStatus.REQUESTED) {
                orderItemRepository.save(orderItem.copy(
                    refundStatus = ItemRefundStatus.REFUNDED
                ))
            }
        }

        // 检查是否所有商品都已批准退款，更新订单状态
        // checkAndUpdateOrderRefundStatus 会根据实际情况判断是 REFUNDED 还是 REFUND_PENDING
        checkAndUpdateOrderRefundStatus(refundRequest.orderId)

        // 获取订单信息（用于后续操作）
        val order = orderRepository.findById(refundRequest.orderId).orElse(null)

        // 更新支付记录状态
        if (order != null) {
            val payments = paymentRepository.findByOrderId(order.id)
            if (payments.isNotEmpty()) {
                val payment = payments.first()
                paymentRepository.save(payment.copy(status = "REFUNDED", updatedAt = now))
            }
        }

        // 更新 order_merchants 表的退款状态和金额
        updateOrderMerchantsForApproved(refundRequest.orderId, refundRequest.amount)

        logger.info("退款申请已同意: refundId=$refundRequestId, orderId=${refundRequest.orderId}")
        return savedRefund
    }

    /**
     * 商家拒绝退款
     * @param refundRequestId 退款申请ID
     * @param reviewedBy 审批人ID（商家管理员）
     * @param rejectReason 拒绝原因
     * @return 更新后的退款申请
     */
    @Transactional
    open fun rejectRefund(refundRequestId: Long, reviewedBy: Long, rejectReason: String): RefundRequest {
        val refundRequest = refundRequestRepository.findById(refundRequestId)
            .orElseThrow { NoSuchElementException("退款申请不存在") }

        if (refundRequest.status != RefundStatus.PENDING) {
            throw IllegalStateException("只有待审批的退款申请可以拒绝")
        }

        if (rejectReason.isBlank()) {
            throw IllegalArgumentException("拒绝原因不能为空")
        }

        val now = LocalDateTime.now()

        // 更新退款申请状态
        val rejectedRefund = refundRequest.copy(
            status = RefundStatus.REJECTED,
            rejectReason = rejectReason,
            reviewedBy = reviewedBy,
            reviewedAt = now,
            updatedAt = now
        )
        val savedRefund = refundRequestRepository.save(rejectedRefund)

        // 取消自动批准任务（商家已主动处理）
        cancelAutoApproveJob(refundRequestId)

        // 更新关联的退款商品明细状态为已拒绝
        val refundItems = refundItemRepository.findByRefundRequestId(refundRequestId)
        for (item in refundItems) {
            refundItemRepository.save(item.copy(
                refundStatus = RefundItemStatus.REJECTED,
                merchantRemark = rejectReason,
                reviewedAt = now
            ))
        }

        // 更新订单项的退款状态
        val orderItems = orderItemRepository.findByOrderId(refundRequest.orderId)
        for (orderItem in orderItems) {
            if (orderItem.refundStatus == ItemRefundStatus.REQUESTED) {
                orderItemRepository.save(orderItem.copy(
                    refundStatus = ItemRefundStatus.REJECTED
                ))
            }
        }

        // 检查订单退款状态（通过 checkAndUpdateOrderRefundStatus 正确判断）
        checkAndUpdateOrderRefundStatus(refundRequest.orderId)

        // 更新 order_merchants 表为无退款状态
        updateOrderMerchantsForRejected(refundRequest.orderId)

        logger.info("退款申请已被拒绝: refundId=$refundRequestId, orderId=${refundRequest.orderId}, reason=$rejectReason")
        return savedRefund
    }

    /**
     * 计算退款申请的整体状态
     * 根据所有退款商品的状态综合判断
     * @param refundRequestId 退款申请ID
     * @return 计算后的状态
     */
    private fun calculateRefundStatus(refundRequestId: Long): RefundStatus {
        val refundItems = refundItemRepository.findByRefundRequestId(refundRequestId)
        
        if (refundItems.isEmpty()) {
            return RefundStatus.PENDING
        }

        val hasPending = refundItems.any { it.refundStatus == RefundItemStatus.PENDING }
        val hasApproved = refundItems.any { it.refundStatus in listOf(RefundItemStatus.APPROVED, RefundItemStatus.REFUNDED) }
        val hasRejected = refundItems.any { it.refundStatus == RefundItemStatus.REJECTED }

        return when {
            hasPending -> RefundStatus.PROCESSING  // 还有待处理的商品
            hasApproved && hasRejected -> RefundStatus.PARTIAL_COMPLETED  // 部分同意部分拒绝
            hasApproved -> RefundStatus.APPROVED  // 全部同意
            hasRejected -> RefundStatus.REJECTED  // 全部拒绝
            else -> RefundStatus.PENDING
        }
    }

    /**
     * 获取退款申请详情
     * @param orderId 订单ID
     * @return 退款申请详情
     */
    @Transactional(readOnly = true)
    open fun getRefundRequestByOrderId(orderId: Long): Map<String, Any?>? {
        // 获取所有退款申请，优先返回最新创建的
        val allRefunds = refundRequestRepository.findAllByOrderId(orderId)
        // 按创建时间倒序，取最新创建的退款申请
        val sortedRefunds = allRefunds.sortedByDescending { it.createdAt }
        val refundRequest = sortedRefunds.firstOrNull() ?: return null

        // 计算实际状态
        val calculatedStatus = calculateRefundStatus(refundRequest.id)

        // 获取退款商品明细
        val refundItems = refundItemRepository.findByRefundRequestId(refundRequest.id)
        val itemsList = refundItems.map { item ->
            // 获取商品图片
            val productImage = try {
                val images = productImageRepository.findByProductIdOrderBySortOrderAsc(item.productId)
                if (images.isNotEmpty()) images.first().url else null
            } catch (e: Exception) {
                null
            }

            mapOf(
                "id" to item.id,
                "orderItemId" to item.orderItemId,
                "productId" to item.productId,
                "productTitle" to item.productTitle,
                "productImage" to productImage,  // 添加商品图片
                "skuAttrs" to item.skuAttrs,
                "quantity" to item.quantity,
                "unitPrice" to item.unitPrice.toString(),
                "subtotal" to item.subtotal.toString(),
                "refundStatus" to item.refundStatus.name,
                "rejectReason" to item.merchantRemark,
                "reviewedAt" to item.reviewedAt?.toString()
            )
        }

        // 计算已退款金额和待退款金额
        val approvedRefundAmount = refundItems
            .filter { it.refundStatus in listOf(RefundItemStatus.APPROVED, RefundItemStatus.REFUNDED) }
            .sumOf { it.subtotal.toDouble() }
            .toBigDecimal()
        val pendingRefundAmount = refundItems
            .filter { it.refundStatus == RefundItemStatus.PENDING }
            .sumOf { it.subtotal.toDouble() }
            .toBigDecimal()
        val rejectedRefundAmount = refundItems
            .filter { it.refundStatus == RefundItemStatus.REJECTED }
            .sumOf { it.subtotal.toDouble() }
            .toBigDecimal()

        // 获取订单信息用于显示
        val order = orderRepository.findById(orderId).orElse(null)

        return mapOf(
            "id" to refundRequest.id,
            "orderId" to refundRequest.orderId,
            "orderNo" to order?.orderNo,
            "userId" to refundRequest.userId,
            "amount" to refundRequest.amount.toString(),
            "reason" to refundRequest.reason,
            // 使用计算后的状态而不是原始状态
            "status" to calculatedStatus.name,
            "originalStatus" to refundRequest.status.name,  // 保留原始状态供参考
            "rejectReason" to refundRequest.rejectReason,
            "reviewedBy" to refundRequest.reviewedBy,
            "reviewedAt" to refundRequest.reviewedAt?.toString(),
            "processedAt" to refundRequest.processedAt?.toString(),
            "createdAt" to refundRequest.createdAt.toString(),
            "updatedAt" to refundRequest.updatedAt.toString(),
            // 倒计时相关字段 - 只有在有待处理商品时才返回
            "deadline" to if (calculatedStatus == RefundStatus.PROCESSING) refundRequest.deadline?.toString() else null,
            "refundScope" to refundRequest.refundScope?.name,
            "autoApproved" to refundRequest.autoApproved,
            "autoApprovedAt" to refundRequest.autoApprovedAt?.toString(),
            // 附加订单信息
            "orderTotalAmount" to order?.totalAmount?.toString(),
            "orderPaidAmount" to order?.paidAmount?.toString(),
            "orderStatus" to order?.status,
            // 退款商品明细
            "items" to itemsList,
            // 添加统计信息
            "itemCount" to refundItems.size,
            "approvedItemCount" to refundItems.count { it.refundStatus in listOf(RefundItemStatus.APPROVED, RefundItemStatus.REFUNDED) },
            "rejectedItemCount" to refundItems.count { it.refundStatus == RefundItemStatus.REJECTED },
            "pendingItemCount" to refundItems.count { it.refundStatus == RefundItemStatus.PENDING },
            // 退款金额统计
            "approvedRefundAmount" to approvedRefundAmount.toString(),  // 已退款金额
            "pendingRefundAmount" to pendingRefundAmount.toString(),  // 待退款金额
            "rejectedRefundAmount" to rejectedRefundAmount.toString(),  // 已拒绝金额
            // 历史退款记录（除当前退款申请外的其他退款申请）
            "refundHistory" to allRefunds
                .filter { it.id != refundRequest.id }  // 排除当前退款申请
                .filter { it.status != RefundStatus.PENDING && it.status != RefundStatus.PROCESSING }  // 只显示已完成的
                .sortedByDescending { it.createdAt }  // 按时间倒序
                .map { historyRefund ->
                    val historyItems = refundItemRepository.findByRefundRequestId(historyRefund.id)
                    val historyCalculatedStatus = calculateRefundStatus(historyRefund.id)
                    mapOf(
                        "id" to historyRefund.id,
                        "amount" to historyRefund.amount.toString(),
                        "reason" to historyRefund.reason,
                        "status" to historyCalculatedStatus.name,
                        "rejectReason" to historyRefund.rejectReason,
                        "reviewedAt" to historyRefund.reviewedAt?.toString(),
                        "createdAt" to historyRefund.createdAt.toString(),
                        "itemCount" to historyItems.size,
                        "items" to historyItems.map { item ->
                            mapOf(
                                "productTitle" to item.productTitle,
                                "quantity" to item.quantity,
                                "refundStatus" to item.refundStatus.name,
                                "rejectReason" to item.merchantRemark
                            )
                        }
                    )
                }
        )
    }

    /**
     * 获取用户的退款申请列表
     * @param userId 用户ID
     * @return 退款申请列表
     */
    @Transactional(readOnly = true)
    open fun getUserRefundRequests(userId: Long): List<Map<String, Any?>> {
        val refundRequests = refundRequestRepository.findByUserId(userId)

        return refundRequests.map { refundRequest ->
            val order = orderRepository.findById(refundRequest.orderId).orElse(null)
            mapOf(
                "id" to refundRequest.id,
                "orderId" to refundRequest.orderId,
                "orderNo" to order?.orderNo,
                "amount" to refundRequest.amount.toString(),
                "reason" to refundRequest.reason,
                "status" to refundRequest.status,
                "rejectReason" to refundRequest.rejectReason,
                "reviewedAt" to refundRequest.reviewedAt?.toString(),
                "createdAt" to refundRequest.createdAt.toString()
            )
        }
    }

    /**
     * 获取订单的历史退款记录（分页）
     * 用于退款详情页的历史退款记录加载更多
     * @param orderId 订单ID
     * @param excludeRefundId 要排除的退款申请ID（当前显示的退款申请）
     * @param page 页码（从1开始）
     * @param pageSize 每页数量
     * @return 包含分页信息的历史退款记录列表
     */
    @Transactional(readOnly = true)
    open fun getOrderRefundHistory(orderId: Long, excludeRefundId: Long, page: Int, pageSize: Int): Map<String, Any?> {
        val allRefunds = refundRequestRepository.findAllByOrderId(orderId)
        
        // 过滤并排序：排除当前退款申请，只保留已完成的退款记录，按时间倒序
        val historyRefunds = allRefunds
            .filter { it.id != excludeRefundId }
            .filter { it.status != RefundStatus.PENDING && it.status != RefundStatus.PROCESSING }
            .sortedByDescending { it.createdAt }
        
        val totalCount = historyRefunds.size
        val totalPages = if (totalCount == 0) 0 else (totalCount + pageSize - 1) / pageSize
        
        // 分页处理
        val startIndex = (page - 1) * pageSize
        val endIndex = minOf(startIndex + pageSize, totalCount)
        val pagedRefunds = if (startIndex < totalCount) historyRefunds.subList(startIndex, endIndex) else emptyList()
        
        val historyList = pagedRefunds.map { historyRefund ->
            val historyItems = refundItemRepository.findByRefundRequestId(historyRefund.id)
            val historyCalculatedStatus = calculateRefundStatus(historyRefund.id)
            mapOf(
                "id" to historyRefund.id,
                "amount" to historyRefund.amount.toString(),
                "reason" to historyRefund.reason,
                "status" to historyCalculatedStatus.name,
                "rejectReason" to historyRefund.rejectReason,
                "reviewedAt" to historyRefund.reviewedAt?.toString(),
                "createdAt" to historyRefund.createdAt.toString(),
                "itemCount" to historyItems.size,
                "items" to historyItems.map { item ->
                    mapOf(
                        "productTitle" to item.productTitle,
                        "quantity" to item.quantity,
                        "refundStatus" to item.refundStatus.name,
                        "rejectReason" to item.merchantRemark
                    )
                }
            )
        }
        
        return mapOf(
            "historyList" to historyList,
            "page" to page,
            "pageSize" to pageSize,
            "totalCount" to totalCount,
            "totalPages" to totalPages,
            "hasMore" to (page < totalPages)
        )
    }

    /**
     * 获取待审批的退款申请列表
     * @return 待审批退款列表
     */
    @Transactional(readOnly = true)
    open fun getPendingRefundRequests(): List<Map<String, Any?>> {
        val refundRequests = refundRequestRepository.findByStatus("PENDING")

        return refundRequests.map { refundRequest ->
            val order = orderRepository.findById(refundRequest.orderId).orElse(null)
            mapOf(
                "id" to refundRequest.id,
                "orderId" to refundRequest.orderId,
                "orderNo" to order?.orderNo,
                "userId" to refundRequest.userId,
                "amount" to refundRequest.amount.toString(),
                "reason" to refundRequest.reason,
                "status" to refundRequest.status,
                "createdAt" to refundRequest.createdAt.toString()
            )
        }
    }

    /**
     * 获取订单中所有申请过退款的商品（按商品维度聚合）
     * @param orderId 订单ID
     * @return 包含商品信息和最新退款状态的列表
     */
    @Transactional(readOnly = true)
    open fun getOrderRefundItems(orderId: Long): Map<String, Any?> {
        // 获取订单的所有商品
        val orderItems = orderItemRepository.findByOrderId(orderId)
        
        // 获取订单的所有退款申请
        val allRefunds = refundRequestRepository.findAllByOrderId(orderId)
        
        // 收集所有涉及退款的商品ID及其退款状态
        val refundItemMap = mutableMapOf<Long, MutableList<RefundItem>>()
        for (refund in allRefunds) {
            val items = refundItemRepository.findByRefundRequestId(refund.id)
            for (item in items) {
                refundItemMap.getOrPut(item.orderItemId) { mutableListOf() }.add(item)
            }
        }
        
        // 只返回申请过退款的商品
        val refundItemsList = orderItems
            .filter { refundItemMap.containsKey(it.id) }
            .map { orderItem ->
                // 获取该商品的所有退款记录
                val itemRefunds = refundItemMap[orderItem.id] ?: emptyList()
                
                // 获取商品图片
                val productImage = try {
                    val images = productImageRepository.findByProductIdOrderBySortOrderAsc(orderItem.productId)
                    if (images.isNotEmpty()) images.first().url else null
                } catch (e: Exception) {
                    null
                }
                
                // 计算该商品的最新退款状态（基于所有退款记录）
                val latestItemStatus = itemRefunds.maxByOrNull { 
                    refundItemRepository.findById(it.id).get().refundRequest?.createdAt ?: it.createdAt 
                }?.refundStatus?.name ?: "NONE"
                
                // 计算总退款金额
                val totalRefundAmount = itemRefunds.sumOf { it.subtotal.toDouble() }.toBigDecimal()
                
                // 获取最新的退款申请ID
                val latestRefundId = itemRefunds.maxByOrNull { it.refundRequestId }?.refundRequestId
                
                mapOf(
                    "orderItemId" to orderItem.id,
                    "productId" to orderItem.productId,
                    "productTitle" to orderItem.productTitle,
                    "productImage" to productImage,
                    "skuAttrs" to orderItem.skuAttrs,
                    "quantity" to orderItem.quantity,
                    "unitPrice" to orderItem.unitPrice.toString(),
                    "totalPrice" to orderItem.totalPrice.toString(),
                    "latestRefundId" to latestRefundId,
                    "latestStatus" to latestItemStatus,
                    "totalRefundAmount" to totalRefundAmount.toString(),
                    "refundCount" to itemRefunds.size,
                    "hasActiveRefund" to itemRefunds.any { 
                        val status = it.refundStatus
                        status == RefundItemStatus.PENDING || status == RefundItemStatus.APPROVED
                    }
                )
            }
        
        return mapOf(
            "orderId" to orderId,
            "totalItems" to refundItemsList.size,
            "refundItems" to refundItemsList
        )
    }

    /**
     * 获取指定商品的退款历史记录
     * @param orderId 订单ID
     * @param itemId 订单商品ID
     * @param page 页码（从1开始）
     * @param pageSize 每页数量
     * @return 包含分页信息的历史退款记录列表
     */
    @Transactional(readOnly = true)
    open fun getItemRefundHistory(orderId: Long, itemId: Long, page: Int, pageSize: Int): Map<String, Any?> {
        // 获取该商品的所有退款记录（通过refund_items）
        val allRefunds = refundRequestRepository.findAllByOrderId(orderId)
        
        // 找出涉及该商品的所有退款申请
        val relevantRefundIds = mutableListOf<Long>()
        for (refund in allRefunds) {
            val items = refundItemRepository.findByRefundRequestId(refund.id)
            if (items.any { it.orderItemId == itemId }) {
                relevantRefundIds.add(refund.id)
            }
        }
        
        // 按创建时间倒序
        val sortedRefunds = allRefunds
            .filter { it.id in relevantRefundIds }
            .sortedByDescending { it.createdAt }
        
        val totalCount = sortedRefunds.size
        val totalPages = if (totalCount == 0) 0 else (totalCount + pageSize - 1) / pageSize
        
        // 分页处理
        val startIndex = (page - 1) * pageSize
        val endIndex = minOf(startIndex + pageSize, totalCount)
        val pagedRefunds = if (startIndex < totalCount) sortedRefunds.subList(startIndex, endIndex) else emptyList()
        
        // 获取订单商品信息
        val orderItem = orderItemRepository.findById(itemId).orElse(null)
        val productImage = orderItem?.let {
            try {
                val images = productImageRepository.findByProductIdOrderBySortOrderAsc(it.productId)
                if (images.isNotEmpty()) images.first().url else null
            } catch (e: Exception) {
                null
            }
        }
        
        val historyList = pagedRefunds.map { refundRequest ->
            // 获取该退款申请中此商品的信息
            val refundItems = refundItemRepository.findByRefundRequestId(refundRequest.id)
            val itemInfo = refundItems.find { it.orderItemId == itemId }
            
            // 计算退款状态（基于商品维度）
            val itemStatus = itemInfo?.refundStatus?.name ?: "NONE"
            val calculatedStatus = when {
                itemStatus == "REFUNDED" -> "已退款"
                itemStatus == "APPROVED" -> "已批准"
                itemStatus == "REJECTED" -> "已拒绝"
                refundRequest.status == RefundStatus.PENDING || refundRequest.status == RefundStatus.PROCESSING -> "待处理"
                refundRequest.status == RefundStatus.CANCELLED -> "已取消"
                else -> itemStatus
            }
            
            mapOf(
                "refundId" to refundRequest.id,
                "refundStatus" to itemStatus,
                "refundStatusDisplay" to calculatedStatus,
                "amount" to (itemInfo?.subtotal?.toString() ?: "0.00"),
                "quantity" to (itemInfo?.quantity ?: 0),
                "reason" to refundRequest.reason,
                "rejectReason" to (itemInfo?.merchantRemark ?: refundRequest.rejectReason),
                "reviewedAt" to (itemInfo?.reviewedAt?.toString() ?: refundRequest.reviewedAt?.toString()),
                "createdAt" to refundRequest.createdAt.toString(),
                "orderRequestStatus" to refundRequest.status.name,
                "orderRequestStatusDisplay" to refundRequest.status.displayName
            )
        }
        
        return mapOf(
            "orderId" to orderId,
            "itemId" to itemId,
            "productTitle" to (orderItem?.productTitle ?: ""),
            "productImage" to productImage,
            "skuAttrs" to orderItem?.skuAttrs,
            "historyList" to historyList,
            "page" to page,
            "pageSize" to pageSize,
            "totalCount" to totalCount,
            "totalPages" to totalPages,
            "hasMore" to (page < totalPages)
        )
    }

    /**
     * 根据ID获取退款申请详情
     * @param refundRequestId 退款申请ID
     * @return 退款申请详情
     */
    @Transactional(readOnly = true)
    open fun getRefundRequestById(refundRequestId: Long): Map<String, Any?>? {
        val refundRequest = refundRequestRepository.findById(refundRequestId).orElse(null) ?: return null
        val order = orderRepository.findById(refundRequest.orderId).orElse(null)

        // 计算实际状态
        val calculatedStatus = calculateRefundStatus(refundRequestId)

        // 获取退款商品明细
        val refundItems = refundItemRepository.findByRefundRequestId(refundRequestId)
        val itemsList = refundItems.map { item ->
            // 获取商品图片
            val productImage = try {
                val images = productImageRepository.findByProductIdOrderBySortOrderAsc(item.productId)
                if (images.isNotEmpty()) images.first().url else null
            } catch (e: Exception) {
                null
            }

            mapOf(
                "id" to item.id,
                "orderItemId" to item.orderItemId,
                "productId" to item.productId,
                "productTitle" to item.productTitle,
                "productImage" to productImage,  // 添加商品图片
                "skuAttrs" to item.skuAttrs,
                "quantity" to item.quantity,
                "unitPrice" to item.unitPrice.toString(),
                "subtotal" to item.subtotal.toString(),
                "refundStatus" to item.refundStatus.name,
                "rejectReason" to item.merchantRemark,
                "reviewedAt" to item.reviewedAt?.toString()
            )
        }

        // 计算已退款金额和待退款金额
        val approvedRefundAmount = refundItems
            .filter { it.refundStatus in listOf(RefundItemStatus.APPROVED, RefundItemStatus.REFUNDED) }
            .sumOf { it.subtotal.toDouble() }
            .toBigDecimal()
        val pendingRefundAmount = refundItems
            .filter { it.refundStatus == RefundItemStatus.PENDING }
            .sumOf { it.subtotal.toDouble() }
            .toBigDecimal()
        val rejectedRefundAmount = refundItems
            .filter { it.refundStatus == RefundItemStatus.REJECTED }
            .sumOf { it.subtotal.toDouble() }
            .toBigDecimal()

        return mapOf(
            "id" to refundRequest.id,
            "orderId" to refundRequest.orderId,
            "orderNo" to order?.orderNo,
            "userId" to refundRequest.userId,
            "amount" to refundRequest.amount.toString(),
            "reason" to refundRequest.reason,
            // 使用计算后的状态而不是原始状态
            "status" to calculatedStatus.name,
            "originalStatus" to refundRequest.status.name,  // 保留原始状态供参考
            "rejectReason" to refundRequest.rejectReason,
            "reviewedBy" to refundRequest.reviewedBy,
            "reviewedAt" to refundRequest.reviewedAt?.toString(),
            "processedAt" to refundRequest.processedAt?.toString(),
            "createdAt" to refundRequest.createdAt.toString(),
            "updatedAt" to refundRequest.updatedAt.toString(),
            // 倒计时相关字段 - 只有在有待处理商品时才返回
            "deadline" to if (calculatedStatus == RefundStatus.PROCESSING) refundRequest.deadline?.toString() else null,
            "refundScope" to refundRequest.refundScope?.name,
            "autoApproved" to refundRequest.autoApproved,
            "autoApprovedAt" to refundRequest.autoApprovedAt?.toString(),
            // 附加订单信息
            "orderTotalAmount" to order?.totalAmount?.toString(),
            "orderPaidAmount" to order?.paidAmount?.toString(),
            "orderStatus" to order?.status,
            // 退款商品明细
            "items" to itemsList,
            // 添加统计信息
            "itemCount" to refundItems.size,
            "approvedItemCount" to refundItems.count { it.refundStatus in listOf(RefundItemStatus.APPROVED, RefundItemStatus.REFUNDED) },
            "rejectedItemCount" to refundItems.count { it.refundStatus == RefundItemStatus.REJECTED },
            "pendingItemCount" to refundItems.count { it.refundStatus == RefundItemStatus.PENDING },
            // 退款金额统计
            "approvedRefundAmount" to approvedRefundAmount.toString(),  // 已退款金额
            "pendingRefundAmount" to pendingRefundAmount.toString(),  // 待退款金额
            "rejectedRefundAmount" to rejectedRefundAmount.toString()  // 已拒绝金额
        )
    }

    /**
     * 取消退款申请
     * @param refundRequestId 退款申请ID
     * @return 操作结果
     */
    @Transactional
    open fun cancelRefundRequest(refundRequestId: Long): Map<String, Any> {
        val refundRequest = refundRequestRepository.findById(refundRequestId).orElse(null)
            ?: return mapOf("success" to false, "message" to "退款申请不存在")

        // 只有待审批的退款可以取消
        if (refundRequest.status != RefundStatus.PENDING) {
            return mapOf("success" to false, "message" to "只有待审批的退款可以取消")
        }

        // 更新状态为已取消
        refundRequest.status = RefundStatus.CANCELLED
        refundRequestRepository.save(refundRequest)

        // 恢复订单项的退款状态
        val refundItems = refundItemRepository.findByRefundRequestId(refundRequestId)
        for (item in refundItems) {
            val orderItem = orderItemRepository.findById(item.orderItemId).orElse(null)
            if (orderItem != null) {
                orderItem.refundStatus = ItemRefundStatus.NONE
                orderItem.refundRequestId = null
                orderItemRepository.save(orderItem)
            }
        }

        // 恢复订单状态（如果需要）
        val order = orderRepository.findById(refundRequest.orderId).orElse(null)
        if (order != null) {
            order.status = "PENDING_SHIPPED"
            orderRepository.save(order)
        }

        return mapOf("success" to true, "message" to "退款申请已取消")
    }

    /**
     * 检查并执行自动批准（供前端调用）
     * @param refundRequestId 退款申请ID
     * @return 操作结果
     */
    @Transactional
    open fun checkAndExecuteAutoApprove(refundRequestId: Long): Map<String, Any> {
        val refundRequest = refundRequestRepository.findById(refundRequestId).orElse(null)
            ?: return mapOf("success" to false, "message" to "退款申请不存在")

        // 检查是否已自动批准
        if (refundRequest.autoApproved == 1) {
            return mapOf("success" to true, "message" to "退款已经自动批准")
        }

        // 检查截止时间（使用 UTC 时间比较）
        val deadline = refundRequest.deadline ?: return mapOf("success" to false, "message" to "没有设置截止时间")
        val nowInstant = Instant.now()
        val deadlineInstant = deadline.atZone(ZoneId.of("UTC")).toInstant()
        if (deadlineInstant.isAfter(nowInstant)) {
            val remainingSeconds = Duration.between(nowInstant, deadlineInstant).seconds
            return mapOf("success" to false, "message" to "退款还未到自动批准时间", "remainingSeconds" to remainingSeconds)
        }

        // 验证状态（只有待处理的退款才能自动批准）
        if (refundRequest.status != RefundStatus.PENDING) {
            return mapOf("success" to false, "message" to "退款状态不是待处理，无法自动批准")
        }

        // 执行自动批准
        val now = LocalDateTime.now()

        // 更新退款申请状态为自动批准
        val updatedRefund = refundRequest.copy(
            status = RefundStatus.AUTO_APPROVED,
            autoApproved = 1,
            autoApprovedAt = now,
            reviewedAt = now,
            updatedAt = now
        )
        refundRequestRepository.save(updatedRefund)

        // 更新关联的退款商品明细状态为已批准
        val refundItems = refundItemRepository.findByRefundRequestId(refundRequestId)
        for (item in refundItems) {
            refundItemRepository.save(item.copy(
                refundStatus = RefundItemStatus.APPROVED,
                reviewedAt = now
            ))
        }

        // 更新订单项的退款状态
        val orderItems = orderItemRepository.findByOrderId(refundRequest.orderId)
        for (orderItem in orderItems) {
            if (orderItem.refundStatus == ItemRefundStatus.REQUESTED) {
                orderItemRepository.save(orderItem.copy(
                    refundStatus = ItemRefundStatus.APPROVED
                ))
            }
        }

        // 更新 order_merchants 表的退款状态
        updateOrderMerchantsForApproved(refundRequest.orderId, refundRequest.amount)

        // 检查是否所有商品都已批准退款，更新订单状态
        checkAndUpdateOrderRefundStatus(refundRequest.orderId)

        return mapOf("success" to true, "message" to "退款已自动批准")
    }

    /**
     * 更新 order_merchants 表的待退款金额
     * 当用户申请退款时调用
     * @param orderId 订单ID
     * @param refundAmount 退款金额（新增的金额）
     * @param isAddingToExisting 是否是添加到已有退款申请（true=累加，false=替换）
     */
    private fun updateOrderMerchantsForRefund(orderId: Long, refundAmount: BigDecimal, isAddingToExisting: Boolean = false) {
        val orderMerchants = orderMerchantRepository.findByOrderId(orderId)
        for (orderMerchant in orderMerchants) {
            val newPendingAmount = if (isAddingToExisting) {
                // 累加到已有退款金额
                (orderMerchant.pendingRefundAmount ?: BigDecimal.ZERO).add(refundAmount)
            } else {
                // 直接设置退款金额
                refundAmount
            }
            val updatedMerchant = orderMerchant.copy(
                pendingRefundAmount = newPendingAmount,
                updatedAt = LocalDateTime.now()
            )
            orderMerchantRepository.save(updatedMerchant)
            logger.info("更新 order_merchants 待退款金额: orderId=$orderId, storeId=${orderMerchant.storeId}, pendingRefundAmount=$newPendingAmount, isAdding=$isAddingToExisting")
        }
    }

    /**
     * 更新 order_merchants 表的退款状态和已退款金额
     * 当商家同意退款或自动批准时调用
     */
    private fun updateOrderMerchantsForApproved(orderId: Long, refundAmount: BigDecimal) {
        val orderMerchants = orderMerchantRepository.findByOrderId(orderId)
        for (orderMerchant in orderMerchants) {
            // 判断是部分退款还是全额退款
            val refundStatus = when {
                refundAmount >= orderMerchant.subtotal -> MerchantRefundStatus.FULL
                refundAmount > BigDecimal.ZERO -> MerchantRefundStatus.PARTIAL
                else -> MerchantRefundStatus.NONE
            }

            val updatedMerchant = orderMerchant.copy(
                refundStatus = refundStatus,
                totalRefundAmount = refundAmount,
                pendingRefundAmount = BigDecimal.ZERO,
                updatedAt = LocalDateTime.now()
            )
            orderMerchantRepository.save(updatedMerchant)
            logger.info("更新 order_merchants 退款状态: orderId=$orderId, storeId=${orderMerchant.storeId}, refundStatus=$refundStatus, totalRefundAmount=$refundAmount")
        }
    }

    /**
     * 更新 order_merchants 表为无退款状态
     * 当商家拒绝退款时调用
     */
    private fun updateOrderMerchantsForRejected(orderId: Long) {
        val orderMerchants = orderMerchantRepository.findByOrderId(orderId)
        for (orderMerchant in orderMerchants) {
            val updatedMerchant = orderMerchant.copy(
                refundStatus = MerchantRefundStatus.NONE,
                totalRefundAmount = BigDecimal.ZERO,
                pendingRefundAmount = BigDecimal.ZERO,
                updatedAt = LocalDateTime.now()
            )
            orderMerchantRepository.save(updatedMerchant)
            logger.info("更新 order_merchants 为无退款: orderId=$orderId, storeId=${orderMerchant.storeId}")
        }
    }

    // ==================== 调试接口 ====================

    /**
     * 调试接口：将订单过期时间设置为10秒后（用于测试过期自动处理）
     * @param orderId 订单ID
     * @return 是否设置成功
     */
    @Transactional
    open fun debugSetExpireIn10Seconds(orderId: Long): Boolean {
        val order = orderRepository.findById(orderId).orElse(null) ?: return false

        // 只有待支付订单可以设置过期时间
        if (order.status != "PENDING") {
            logger.warn("调试接口: 订单 $orderId 状态不是PENDING，无法设置过期时间")
            return false
        }

        // 设置过期时间为10秒后
        val newExpireAt = LocalDateTime.now().plusSeconds(10)
        order.expireAt = newExpireAt
        order.updatedAt = LocalDateTime.now()
        orderRepository.save(order)

        logger.info("调试接口: 订单 $orderId 过期时间已设置为 $newExpireAt (10秒后)")
        return true
    }
}
