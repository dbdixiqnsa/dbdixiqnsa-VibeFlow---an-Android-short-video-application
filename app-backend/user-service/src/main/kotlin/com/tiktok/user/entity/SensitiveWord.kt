package com.tiktok.user.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 敏感词实体
 */
@Entity
@Table(name = "bk_sensitive_words")
class SensitiveWord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(nullable = false, unique = true)
    var word: String = ""

    @Column(name = "category")
    var category: String? = null

    @Column(name = "status")
    var status: Int = 1  // 1 = 启用, 0 = 禁用

    @Column(name = "created_at")
    var createdAt: LocalDateTime? = null

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null

    // JPA 需要无参构造函数
    constructor()

    // 全参构造函数
    constructor(word: String, category: String?, status: Int) {
        this.word = word
        this.category = category
        this.status = status
    }

    companion object {
        const val STATUS_ENABLED = 1
        const val STATUS_DISABLED = 0
    }
}
