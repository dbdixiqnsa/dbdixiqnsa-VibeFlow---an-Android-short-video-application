package com.tiktok.user.entity

import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 举报实体
 */
@Entity
@Table(name = "reports", indexes = [
    Index(name = "idx_reporter_id", columnList = "reporter_id"),
    Index(name = "idx_type", columnList = "type"),
    Index(name = "idx_target_id", columnList = "target_id"),
    Index(name = "idx_status", columnList = "status")
])
class Report {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "reporter_id", nullable = false)
    var reporterId: Long = 0

    @Column(name = "type", nullable = false)
    var type: Int = 0

    @Column(name = "target_id", nullable = false)
    var targetId: Long = 0

    @Column(name = "reason", nullable = false)
    var reason: Int = 0

    @Column(name = "description", columnDefinition = "TEXT")
    var description: String? = null

    @Column(name = "status")
    var status: Int? = 0

    @Column(name = "handler_id")
    var handlerId: Long? = null

    @Column(name = "handle_result", columnDefinition = "TEXT")
    var handleResult: String? = null

    @Column(name = "penalty")
    var penalty: Int? = null

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()
}
