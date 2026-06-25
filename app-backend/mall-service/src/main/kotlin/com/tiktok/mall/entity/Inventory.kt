package com.tiktok.mall.entity

import java.time.LocalDateTime
import javax.persistence.Column
import javax.persistence.Entity
import javax.persistence.GeneratedValue
import javax.persistence.GenerationType
import javax.persistence.Id
import javax.persistence.Table

/**
 * 库存实体，对应表 `inventory`
 */
@Entity
@Table(name = "inventory")
class Inventory() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "sku_id", nullable = false)
    var skuId: Long = 0

    @Column(nullable = false)
    var stock: Long = 0

    @Column(nullable = false)
    var reserved: Long = 0

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        id: Long = 0,
        skuId: Long,
        stock: Long = 0,
        reserved: Long = 0,
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.skuId = skuId
        this.stock = stock
        this.reserved = reserved
        this.updatedAt = updatedAt
    }
}

