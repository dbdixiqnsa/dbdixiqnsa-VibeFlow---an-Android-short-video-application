package com.tiktok.mall.service

import com.tiktok.mall.dto.*
import com.tiktok.mall.entity.*
import com.tiktok.mall.repository.*
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import redis.clients.jedis.Jedis
import redis.clients.jedis.JedisPool
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime

/**
 * 优惠券服务
 * 包含Redis分布式锁实现优惠券防超发
 */
@Service
class CouponService(
    private val couponRepository: CouponRepository,
    private val userCouponRepository: UserCouponRepository,
    private val userRepository: UserRepository,
    private val jedisPool: JedisPool,
    private val orderRepository: OrderRepository? = null
) {
    private val logger = LoggerFactory.getLogger(CouponService::class.java)

    // Redis锁key前缀
    private val LOCK_KEY_PREFIX = "coupon:lock:"
    // 锁超时时间（秒）
    private val LOCK_TIMEOUT = 5L

    /**
     * 获取用户的所有优惠券
     */
    @Transactional(readOnly = true)
    fun getUserCoupons(userId: Long, status: String?): List<UserCouponDTO> {
        val userCoupons = if (status.isNullOrEmpty() || status == "ALL") {
            userCouponRepository.findByUserIdOrderByReceivedAtDesc(userId)
        } else {
            when (status.uppercase()) {
                "UNUSED" -> userCouponRepository.findByUserIdAndStatusOrderByReceivedAtDesc(userId, UserCouponStatus.UNUSED)
                "FROZEN" -> userCouponRepository.findByUserIdAndStatusOrderByReceivedAtDesc(userId, UserCouponStatus.FROZEN)
                "USED" -> userCouponRepository.findByUserIdAndStatusOrderByReceivedAtDesc(userId, UserCouponStatus.USED)
                "EXPIRED" -> userCouponRepository.findByUserIdAndStatusOrderByReceivedAtDesc(userId, UserCouponStatus.EXPIRED)
                else -> userCouponRepository.findByUserIdOrderByReceivedAtDesc(userId)
            }
        }

        return userCoupons.map { uc ->
            val coupon = couponRepository.findById(uc.couponId).orElse(null)
            if (coupon != null) {
                UserCouponDTO.fromEntityWithCoupon(
                    userCoupon = uc,
                    couponName = coupon.name,
                    couponType = coupon.type.name,
                    thresholdAmount = coupon.thresholdAmount,
                    discountValue = coupon.discountValue,
                    maxDiscountAmount = coupon.maxDiscountAmount
                )
            } else {
                UserCouponDTO.fromEntity(uc, null)
            }
        }
    }

    /**
     * 获取用户可用的优惠券
     */
    @Transactional(readOnly = true)
    fun getAvailableCoupons(userId: Long, orderAmount: BigDecimal?): List<UserCouponDTO> {
        val now = LocalDateTime.now()
        val availableCoupons = userCouponRepository.findAvailableCouponsByUserId(userId, now)

        return availableCoupons.mapNotNull { uc ->
            val coupon = couponRepository.findById(uc.couponId).orElse(null) ?: return@mapNotNull null
            if (orderAmount != null && coupon.thresholdAmount > orderAmount) {
                return@mapNotNull null
            }
            UserCouponDTO.fromEntityWithCoupon(
                userCoupon = uc,
                couponName = coupon.name,
                couponType = coupon.type.name,
                thresholdAmount = coupon.thresholdAmount,
                discountValue = coupon.discountValue,
                maxDiscountAmount = coupon.maxDiscountAmount
            ).copy(isUsable = orderAmount?.let { it >= coupon.thresholdAmount } ?: true)
        }
    }

    /**
     * 领取优惠券（使用Redis分布式锁防超发）
     */
    @Transactional
    fun claimCoupon(userId: Long, couponId: Long): Result<String> {
        val lockKey = "$LOCK_KEY_PREFIX$couponId"
        var jedis: Jedis? = null

        try {
            // 检查是否已领取
            val existingClaim = userCouponRepository.findByUserIdAndCouponId(userId, couponId)
            if (existingClaim != null) {
                return Result.failure(Exception("您已领取过该优惠券"))
            }

            // 获取锁
            jedis = jedisPool.resource
            val lockAcquired = jedis.setnx(lockKey, userId.toString())
            if (lockAcquired == 0L) {
                for (i in 1..3) {
                    Thread.sleep((100 * i).toLong())
                    val retryLock = jedis.setnx(lockKey, userId.toString())
                    if (retryLock == 1L) break
                }
                if (jedis.get(lockKey) != userId.toString()) {
                    return Result.failure(Exception("系统繁忙，请稍后重试"))
                }
            }
            jedis.expire(lockKey, LOCK_TIMEOUT)

            // 查询优惠券
            val coupon = couponRepository.findById(couponId).orElse(null)
                ?: return releaseLockSimple(jedis, lockKey, Result.failure(Exception("优惠券不存在")))

            // 检查状态
            if (coupon.status != 1) {
                return releaseLockSimple(jedis, lockKey, Result.failure(Exception("优惠券已下架")))
            }

            val now = LocalDateTime.now()
            if (coupon.startTime != null && now.isBefore(coupon.startTime)) {
                return releaseLockSimple(jedis, lockKey, Result.failure(Exception("优惠券还未开始")))
            }
            // 永久优惠券不检查过期时间
            if (!coupon.isPermanent && coupon.endTime != null && now.isAfter(coupon.endTime)) {
                return releaseLockSimple(jedis, lockKey, Result.failure(Exception("优惠券已过期")))
            }

            // 检查新用户限制
            if (coupon.isNewUserOnly) {
                val user = userRepository.findById(userId).orElse(null)
                    ?: return releaseLockSimple(jedis, lockKey, Result.failure(Exception("用户不存在")))
                if (user.hasReceivedNewUserCoupon) {
                    return releaseLockSimple(jedis, lockKey, Result.failure(Exception("该券仅限新用户领取")))
                }
            }

            // 检查库存
            if (coupon.totalCount != null) {
                val remaining = coupon.totalCount!! - coupon.claimedCount
                if (remaining <= 0) {
                    return releaseLockSimple(jedis, lockKey, Result.failure(Exception("优惠券已领完")))
                }
            }

            // 原子递增
            val updated = couponRepository.incrementClaimedCount(couponId)
            if (updated == 0) {
                return releaseLockSimple(jedis, lockKey, Result.failure(Exception("优惠券已领完")))
            }

            // 创建记录
            val userCoupon = UserCoupon(
                userId = userId,
                couponId = couponId,
                status = UserCouponStatus.UNUSED,
                receivedAt = now,
                expireAt = coupon.endTime,
                isPermanent = coupon.isPermanent
            )
            userCouponRepository.save(userCoupon)

            // 标记新用户
            if (coupon.isNewUserOnly) {
                userRepository.markNewUserCouponReceived(userId)
            }

            logger.info("用户 $userId 成功领取优惠券 $couponId")
            return releaseLockSimple(jedis, lockKey, Result.success("领取成功"))

        } catch (e: Exception) {
            logger.error("领取优惠券失败", e)
            if (couponId > 0) {
                try { couponRepository.decrementClaimedCount(couponId) } catch (_: Exception) {}
            }
            return Result.failure(Exception("领取失败: ${e.message}"))
        } finally {
            jedis?.close()
        }
    }

    private fun releaseLockSimple(jedis: Jedis?, lockKey: String, result: Result<String>): Result<String> {
        try { jedis?.del(lockKey) } catch (_: Exception) {}
        return result
    }

    /**
     * 冻结优惠券（创建订单时调用，将优惠券标记为已预留）
     * @param userCouponId 用户优惠券ID
     * @param orderId 订单ID
     */
    @Transactional
    fun freezeCoupon(userCouponId: Long, orderId: Long): Result<DiscountResult> {
        val userCoupon = userCouponRepository.findById(userCouponId).orElse(null)
            ?: return Result.failure(Exception("优惠券不存在"))

        if (userCoupon.status != UserCouponStatus.UNUSED) {
            return Result.failure(Exception("该优惠券不可使用"))
        }
        // 永久优惠券不检查过期时间
        if (!userCoupon.isPermanent && userCoupon.expireAt != null && LocalDateTime.now().isAfter(userCoupon.expireAt)) {
            return Result.failure(Exception("优惠券已过期"))
        }

        val coupon = couponRepository.findById(userCoupon.couponId).orElse(null)
            ?: return Result.failure(Exception("优惠券不存在"))

        val updated = userCouponRepository.freezeById(userCouponId, orderId)
        if (updated == 0) {
            return Result.failure(Exception("冻结失败，状态已变更"))
        }

        val discountResult = DiscountResult(
            couponId = coupon.id,
            couponName = coupon.name,
            originalAmount = BigDecimal.ZERO,
            discountAmount = coupon.discountValue,
            finalAmount = BigDecimal.ZERO,
            discountDesc = CouponDTO.fromEntity(coupon).getDiscountDesc()
        )
        return Result.success(discountResult)
    }

    /**
     * 确认使用优惠券（支付成功时调用，将冻结的优惠券标记为已使用）
     * @param orderId 订单ID
     * @return 确认的优惠券数量
     */
    @Transactional
    fun confirmCouponUsed(orderId: Long): Int {
        val updated = userCouponRepository.confirmUsedByOrderId(orderId, LocalDateTime.now())
        logger.info("确认优惠券已使用: orderId=$orderId, updated=$updated")
        return updated
    }

    /**
     * 恢复优惠券（订单取消或过期时调用，将冻结的优惠券恢复为未使用）
     * @param orderId 订单ID
     * @return 恢复的优惠券数量
     */
    @Transactional
    fun unfreezeCouponByOrderId(orderId: Long): Int {
        val updated = userCouponRepository.unfreezeByOrderId(orderId)
        if (updated > 0) {
            logger.info("订单 $orderId 的优惠券已解冻恢复: $updated 张")
        }
        return updated
    }

    /**
     * 计算优惠金额（根据用户优惠券ID计算，适用于创建订单时）
     * @param userCouponId 用户优惠券记录ID（前端传递的couponId实际是这个）
     * @param orderAmount 订单金额
     */
    fun calculateDiscount(userCouponId: Long, orderAmount: BigDecimal): DiscountResult? {
        // 先根据 userCouponId 查找用户优惠券记录
        val userCoupon = userCouponRepository.findById(userCouponId).orElse(null) ?: return null
        // 再根据 couponId 查找优惠券信息
        val coupon = couponRepository.findById(userCoupon.couponId).orElse(null) ?: return null

        var discountAmount: BigDecimal
        when (coupon.type) {
            CouponType.FULL_REDUCE -> discountAmount = coupon.discountValue
            CouponType.DISCOUNT -> {
                val discountRate = BigDecimal.ONE.subtract(coupon.discountValue)
                discountAmount = orderAmount.multiply(discountRate)
                val maxDiscount = coupon.maxDiscountAmount
                if (maxDiscount != null && discountAmount > maxDiscount) {
                    discountAmount = maxDiscount
                }
            }
        }

        val finalAmount = orderAmount.subtract(discountAmount).coerceAtLeast(BigDecimal.ZERO)
        return DiscountResult(
            couponId = coupon.id,
            couponName = coupon.name,
            originalAmount = orderAmount,
            discountAmount = discountAmount.setScale(2, RoundingMode.HALF_UP),
            finalAmount = finalAmount.setScale(2, RoundingMode.HALF_UP),
            discountDesc = CouponDTO.fromEntity(coupon).getDiscountDesc()
        )
    }

    /**
     * 计算优惠金额（根据优惠券ID计算，适用于内部调用）
     * @param couponId 优惠券ID
     * @param orderAmount 订单金额
     */
    fun calculateDiscountByCouponId(couponId: Long, orderAmount: BigDecimal): DiscountResult? {
        val coupon = couponRepository.findById(couponId).orElse(null) ?: return null

        var discountAmount: BigDecimal
        when (coupon.type) {
            CouponType.FULL_REDUCE -> discountAmount = coupon.discountValue
            CouponType.DISCOUNT -> {
                val discountRate = BigDecimal.ONE.subtract(coupon.discountValue)
                discountAmount = orderAmount.multiply(discountRate)
                val maxDiscount = coupon.maxDiscountAmount
                if (maxDiscount != null && discountAmount > maxDiscount) {
                    discountAmount = maxDiscount
                }
            }
        }

        val finalAmount = orderAmount.subtract(discountAmount).coerceAtLeast(BigDecimal.ZERO)
        return DiscountResult(
            couponId = coupon.id,
            couponName = coupon.name,
            originalAmount = orderAmount,
            discountAmount = discountAmount.setScale(2, RoundingMode.HALF_UP),
            finalAmount = finalAmount.setScale(2, RoundingMode.HALF_UP),
            discountDesc = CouponDTO.fromEntity(coupon).getDiscountDesc()
        )
    }

    /**
     * 根据用户优惠券ID获取优惠券信息
     * @param userCouponId 用户优惠券记录ID（前端传递的couponId实际是这个）
     * @param userId 用户ID（用于验证）
     * @return 包含优惠券详情的Map
     */
    fun getCouponById(userCouponId: Long, userId: Long): Map<String, Any>? {
        val userCoupon = userCouponRepository.findById(userCouponId).orElse(null) ?: return null
        // 验证是否是同一用户的优惠券
        if (userCoupon.userId != userId) return null
        val coupon = couponRepository.findById(userCoupon.couponId).orElse(null) ?: return null

        return mapOf(
            "id" to coupon.id,
            "name" to coupon.name,
            "type" to coupon.type.name,
            "thresholdAmount" to coupon.thresholdAmount.toString(),
            "discount" to coupon.discountValue.toString(),
            "maxDiscountAmount" to (coupon.maxDiscountAmount?.toString() ?: ""),
            "status" to userCoupon.status.name,
            "expireAt" to userCoupon.expireAt.toString()
        )
    }

    /**
     * 获取可领取的优惠券
     */
    fun getAvailableCouponsForClaim(userId: Long): List<CouponDTO> {
        val now = LocalDateTime.now()
        // 查询所有上架的优惠券（包括永久优惠券）
        val allCoupons = couponRepository.findByStatus(1)

        return allCoupons.mapNotNull { coupon ->
            // 检查优惠券状态
            if (coupon.status != 1) return@mapNotNull null

            // 检查是否在有效期（永久优惠券不检查日期）
            if (!coupon.isPermanent) {
                if (coupon.startTime != null && now.isBefore(coupon.startTime)) return@mapNotNull null
                if (coupon.endTime != null && now.isAfter(coupon.endTime)) return@mapNotNull null
            }

            // 检查新用户限制
            if (coupon.isNewUserOnly) {
                val user = userRepository.findById(userId).orElse(null)
                if (user == null || user.hasReceivedNewUserCoupon) return@mapNotNull null
            }

            // 检查是否已领取
            if (userCouponRepository.findByUserIdAndCouponId(userId, coupon.id) != null) {
                return@mapNotNull null
            }

            CouponDTO.fromEntity(coupon)
        }
    }

    /**
     * 获取新用户优惠券
     */
    fun getNewUserCoupon(): CouponDTO? {
        val now = LocalDateTime.now()
        val coupons = couponRepository.findByStatus(1)
        return coupons.find { coupon ->
            coupon.isNewUserOnly && (coupon.isPermanent || coupon.endTime == null || now.isBefore(coupon.endTime))
        }?.let { CouponDTO.fromEntity(it) }
    }

    /**
     * 检查是否已领取新用户券
     */
    fun hasReceivedNewUserCoupon(userId: Long): Boolean {
        return userRepository.hasReceivedNewUserCoupon(userId) ?: false
    }

    /**
     * 定时更新过期优惠券
     */
    @Scheduled(fixedRate = 3600000)
    @Transactional
    fun expireUserCoupons() {
        try {
            val now = LocalDateTime.now()
            val expiredCount = userCouponRepository.expireCoupons(now)
            if (expiredCount > 0) {
                logger.info("定时更新过期优惠券: $expiredCount 张")
            }
        } catch (e: Exception) {
            logger.error("定时更新过期优惠券失败", e)
        }
    }

    /**
     * 恢复优惠券（订单取消或过期时调用，将冻结的优惠券恢复为未使用）
     * @param orderId 订单ID
     * @return 恢复的优惠券数量
     */
    @Transactional
    fun restoreCouponByOrderId(orderId: Long): Int {
        // 直接调用解冻方法恢复优惠券
        return unfreezeCouponByOrderId(orderId)
    }
}
