package com.tiktok.user.entity

import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 视频审核记录实体类
 */
@Entity
@Table(name = "video_audits", indexes = [
    Index(name = "idx_video_id", columnList = "video_id"),
    Index(name = "idx_user_id", columnList = "user_id"),
    Index(name = "idx_auditor_id", columnList = "auditor_id"),
    Index(name = "idx_audit_status", columnList = "audit_status"),
    Index(name = "idx_created_at", columnList = "created_at")
])
class VideoAudit() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long = 0

    @Column(name = "video_id", nullable = false)
    var videoId: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "auditor_id")
    var auditorId: Long? = null

    @Column(name = "audit_status", nullable = false)
    var auditStatus: Int = 0 // 0-待审核, 1-审核中, 2-通过, 3-拒绝

    @Column(name = "audit_result", length = 500)
    var auditResult: String? = null

    @Column(name = "reject_reason", length = 500)
    var rejectReason: String? = null

    @Column(name = "audit_type")
    var auditType: Int = 0 // 0-自动创建, 1-人工审核

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        videoId: Long,
        userId: Long,
        auditStatus: Int = 0,
        auditType: Int = 0
    ) : this() {
        this.videoId = videoId
        this.userId = userId
        this.auditStatus = auditStatus
        this.auditType = auditType
    }

    /**
     * 获取审核状态描述
     */
    fun getAuditStatusDescription(): String {
        return when (auditStatus) {
            0 -> "待审核"
            1 -> "审核中"
            2 -> "通过"
            3 -> "拒绝"
            else -> "未知"
        }
    }
}
