package com.tiktok.mall.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 退款自动同意任务实体，对应表 `refund_auto_approve_jobs`
 * 用于7天自动同意退款机制
 */
@Entity
@Table(name = "refund_auto_approve_jobs")
class RefundAutoApproveJob() {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "refund_request_id", nullable = false)
    var refundRequestId: Long = 0

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_request_id", insertable = false, updatable = false)
    var refundRequest: RefundRequest? = null

    @Column(name = "scheduled_at", nullable = false)
    var scheduledAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "executed_at")
    var executedAt: LocalDateTime? = null

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var status: AutoApproveJobStatus = AutoApproveJobStatus.PENDING

    @Column(name = "error_message", columnDefinition = "TEXT")
    var errorMessage: String? = null

    @Column(name = "created_at")
    var createdAt: LocalDateTime = LocalDateTime.now()

    /**
     * 全参构造函数
     */
    constructor(
        id: Long = 0,
        refundRequestId: Long,
        scheduledAt: LocalDateTime,
        executedAt: LocalDateTime? = null,
        status: AutoApproveJobStatus = AutoApproveJobStatus.PENDING,
        errorMessage: String? = null,
        createdAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.refundRequestId = refundRequestId
        this.scheduledAt = scheduledAt
        this.executedAt = executedAt
        this.status = status
        this.errorMessage = errorMessage
        this.createdAt = createdAt
    }

    /**
     * 模拟 data class 的 copy 方法
     */
    fun copy(
        id: Long = this.id,
        refundRequestId: Long = this.refundRequestId,
        scheduledAt: LocalDateTime = this.scheduledAt,
        executedAt: LocalDateTime? = this.executedAt,
        status: AutoApproveJobStatus = this.status,
        errorMessage: String? = this.errorMessage,
        createdAt: LocalDateTime = this.createdAt
    ): RefundAutoApproveJob {
        return RefundAutoApproveJob(
            id = id,
            refundRequestId = refundRequestId,
            scheduledAt = scheduledAt,
            executedAt = executedAt,
            status = status,
            errorMessage = errorMessage,
            createdAt = createdAt
        )
    }
}

/**
 * 自动批准任务状态枚举
 */
enum class AutoApproveJobStatus(val value: String, val displayName: String) {
    PENDING("PENDING", "待执行"),
    EXECUTED("EXECUTED", "已执行"),
    FAILED("FAILED", "执行失败");

    companion object {
        fun fromValue(value: String): AutoApproveJobStatus {
            return entries.find { it.value == value } ?: PENDING
        }
    }
}
