package com.tiktok.mall.repository

import com.tiktok.mall.entity.AutoApproveJobStatus
import com.tiktok.mall.entity.RefundAutoApproveJob
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
interface RefundAutoApproveJobRepository : JpaRepository<RefundAutoApproveJob, Long> {

    /**
     * 根据退款申请ID查询自动批准任务
     */
    fun findByRefundRequestId(refundRequestId: Long): RefundAutoApproveJob?

    /**
     * 查询待执行的任务（状态为PENDING且计划执行时间已过）
     */
    fun findByStatusAndScheduledAtBefore(status: AutoApproveJobStatus, scheduledAt: LocalDateTime): List<RefundAutoApproveJob>

    /**
     * 根据状态查询任务
     */
    fun findByStatus(status: AutoApproveJobStatus): List<RefundAutoApproveJob>

    /**
     * 删除指定退款申请的所有任务
     */
    fun deleteByRefundRequestId(refundRequestId: Long)
}
