package com.tiktok.user.repository

import com.tiktok.user.entity.Report
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/**
 * 举报数据访问接口
 */
@Repository
interface ReportRepository : JpaRepository<Report, Long> {

    /**
     * 检查用户是否已经举报过该目标
     */
    fun existsByReporterIdAndTypeAndTargetId(reporterId: Long, type: Int, targetId: Long): Boolean

    /**
     * 根据举报者ID查询举报记录
     */
    fun findByReporterId(reporterId: Long): List<Report>
}
