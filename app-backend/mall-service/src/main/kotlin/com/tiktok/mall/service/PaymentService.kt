package com.tiktok.mall.service

import com.tiktok.common.exception.DuplicateOperationException
import com.tiktok.mall.entity.Order
import com.tiktok.mall.entity.Payment
import com.tiktok.mall.repository.OrderItemRepository
import com.tiktok.mall.repository.OrderRepository
import com.tiktok.mall.repository.PaymentRepository
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.Instant

/**
 * 支付服务（mock 实现）
 */
@Service
open class PaymentService @Autowired constructor(
    private val paymentRepository: PaymentRepository,
    private val orderRepository: OrderRepository,
    private val orderItemRepository: OrderItemRepository
) {

    /**
     * 模拟支付：将支付状态置为 SUCCESS，并更新订单状态为 PENDING_SHIPPED（待发货）
     * @param alipayTradeNo 支付宝交易号（可选，真实支付宝支付时传入）
     */
    @Transactional
    open fun mockPay(orderId: Long, alipayTradeNo: String? = null): Payment {
        val payments = paymentRepository.findByOrderId(orderId)
        val payment = payments.firstOrNull() ?: throw NoSuchElementException("支付记录不存在")

        if (payment.status == "SUCCESS") {
            throw DuplicateOperationException("订单已付款成功，请勿重复提交")
        }

        // 确定要使用的交易号
        val tradeNo = alipayTradeNo ?: "MOCK_" + Instant.now().toEpochMilli().toString()

        // 更新支付记录
        val paid = payment.copy(status = "SUCCESS", providerTradeNo = tradeNo)
        paymentRepository.save(paid)

        // 更新订单：设置已支付金额、支付宝交易号、状态，并清空过期时间
        val order = orderRepository.findById(orderId).orElseThrow { NoSuchElementException("订单不存在") }
        val updatedOrder = order.copy(
            paidAmount = payment.amount,
            status = "PENDING_SHIPPED",
            alipayTradeNo = tradeNo,  // 保存支付宝交易号到订单表
            expireAt = null
        )
        orderRepository.save(updatedOrder)

        return paid
    }
}

