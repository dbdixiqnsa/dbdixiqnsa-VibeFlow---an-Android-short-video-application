package com.tiktok.mall.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 用户实体（简化版，仅用于查询）
 */
@Entity
@Table(name = "users")
class User {
    @Id
    var id: Long = 0

    @Column(length = 50)
    var username: String? = null

    @Column(length = 20)
    var phone: String? = null

    @Column(name = "has_received_new_user_coupon", columnDefinition = "TINYINT DEFAULT 0")
    var hasReceivedNewUserCoupon: Boolean = false

    constructor()

    constructor(id: Long, username: String?, phone: String?, hasReceivedNewUserCoupon: Boolean) {
        this.id = id
        this.username = username
        this.phone = phone
        this.hasReceivedNewUserCoupon = hasReceivedNewUserCoupon
    }
}
