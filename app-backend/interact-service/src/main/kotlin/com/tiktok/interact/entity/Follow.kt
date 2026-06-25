package com.tiktok.interact.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 关注实体
 * 说明：为兼容 JPA/Hibernate，要提供无参构造器，Hibernate 会通过反射实例化实体。
 */
@Entity
@Table(
    name = "follows",
    uniqueConstraints = [UniqueConstraint(columnNames = ["user_id", "follow_user_id"], name = "uk_user_follow")]
)
class Follow() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(nullable = false, name = "user_id")
    var userId: Long = 0

    @Column(nullable = false, name = "follow_user_id")
    var followUserId: Long = 0

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    /**
     * 便捷构造函数：用于在代码中方便创建实体
     */
    constructor(userId: Long, followUserId: Long) : this() {
        this.userId = userId
        this.followUserId = followUserId
        this.createdAt = LocalDateTime.now()
    }
}

