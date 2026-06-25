package com.tiktok.user.repository

import com.tiktok.user.entity.VideoAudit
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/**
 * 视频审核记录数据访问接口
 */
@Repository
interface VideoAuditRepository : JpaRepository<VideoAudit, Long> {

    /**
     * 根据视频ID查询审核记录
     */
    fun findByVideoId(videoId: Long): VideoAudit?

    /**
     * 根据用户ID查询审核记录
     */
    fun findByUserId(userId: Long): List<VideoAudit>

    /**
     * 根据审核状态查询审核记录
     */
    fun findByAuditStatus(auditStatus: Int): List<VideoAudit>

    /**
     * 根据视频ID删除审核记录
     */
    fun deleteByVideoId(videoId: Long)
}
