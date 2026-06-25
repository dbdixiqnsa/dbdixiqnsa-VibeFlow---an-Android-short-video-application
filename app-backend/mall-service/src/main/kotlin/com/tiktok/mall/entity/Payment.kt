package com.tiktok.mall.entity

import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.Column
import javax.persistence.Entity
import javax.persistence.GeneratedValue
import javax.persistence.GenerationType
import javax.persistence.Id
import javax.persistence.Table

/**
 * 支付记录实体，对应表 `payments`
 */
@Entity
@Table(name = "payments")
class Payment() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "order_id", nullable = false)
    var orderId: Long = 0

    @Column(precision = 12, scale = 2, nullable = false)
    var amount: BigDecimal = BigDecimal.ZERO

    @Column(nullable = false)
    var status: String = "INIT"

    @Column
    var provider: String? = "MOCK"

    @Column(name = "provider_trade_no")
    var providerTradeNo: String? = null

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        id: Long = 0,
        orderId: Long,
        amount: BigDecimal = BigDecimal.ZERO,
        status: String = "INIT",
        provider: String? = "MOCK",
        providerTradeNo: String? = null,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.orderId = orderId
        this.amount = amount
        this.status = status
        this.provider = provider
        this.providerTradeNo = providerTradeNo
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }

    /**
     * 模拟 data class 的 copy 方法
     */
    fun copy(
        id: Long = this.id,
        orderId: Long = this.orderId,
        amount: BigDecimal = this.amount,
        status: String = this.status,
        provider: String? = this.provider,
        providerTradeNo: String? = this.providerTradeNo,
        createdAt: LocalDateTime = this.createdAt,
        updatedAt: LocalDateTime = this.updatedAt
    ): Payment {
        return Payment(
            id = id,
            orderId = orderId,
            amount = amount,
            status = status,
            provider = provider,
            providerTradeNo = providerTradeNo,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}

