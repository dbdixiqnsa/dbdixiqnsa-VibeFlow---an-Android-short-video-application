package com.tiktok.user.repository

import com.tiktok.user.entity.Video
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 视频数据访问接口
 */
@Repository
interface VideoRepository : JpaRepository<Video, Long> {

    /**
     * 根据用户ID查询视频列表
     */
    fun findByUserId(userId: Long, pageable: Pageable): Page<Video>

    /**
     * 根据用户ID和状态查询视频列表（status=2已完成, auditStatus=2通过）
     */
    fun findByUserIdAndStatus(userId: Long, status: Int, pageable: Pageable): Page<Video>

    /**
     * 根据用户ID和审核状态查询视频列表
     */
    fun findByUserIdAndAuditStatus(userId: Long, auditStatus: Int, pageable: Pageable): Page<Video>

    /**
     * 查询公开的视频列表（status=2已完成 且 auditStatus=2通过 且 privacy=0公开）
     */
    @Query("SELECT v FROM Video v WHERE v.status = 2 AND v.auditStatus = 2 AND v.privacy = 0 ORDER BY v.createdAt DESC")
    fun findPublicVideos(pageable: Pageable): Page<Video>

    /**
     * 根据标签查询视频列表
     */
    @Query("SELECT v FROM Video v WHERE v.status = 2 AND v.auditStatus = 2 AND v.privacy = 0 AND v.tags LIKE %:tag% ORDER BY v.createdAt DESC")
    fun findByTag(@Param("tag") tag: String, pageable: Pageable): Page<Video>

    /**
     * 统计用户的视频数量
     */
    fun countByUserId(userId: Long): Long

    /**
     * 统计用户的公开视频数量
     */
    @Query("SELECT COUNT(v) FROM Video v WHERE v.userId = :userId AND v.status = 2 AND v.auditStatus = 2 AND v.privacy = 0")
    fun countPublicVideosByUserId(@Param("userId") userId: Long): Long

    /**
     * 搜索视频（标题或描述包含关键词）
     */
    @Query("SELECT v FROM Video v WHERE v.status = 2 AND v.auditStatus = 2 AND v.privacy = 0 AND (v.title LIKE %:keyword% OR v.description LIKE %:keyword%) ORDER BY v.createdAt DESC")
    fun searchVideos(keyword: String, pageable: Pageable): Page<Video>

    /**
     * 根据ID查询视频（带用户ID校验）
     */
    @Query("SELECT v FROM Video v WHERE v.id = :videoId AND v.userId = :userId")
    fun findByIdAndUserId(@Param("videoId") videoId: Long, @Param("userId") userId: Long): Video?

    /**
     * 批量查询视频
     */
    fun findByIdIn(ids: List<Long>): List<Video>

    /**
     * 根据分类ID查询视频
     */
    fun findByCategoryId(categoryId: Long, pageable: Pageable): Page<Video>

    /**
     * 查询热门视频（按热度评分排序）
     */
    @Query("SELECT v FROM Video v WHERE v.status = 2 AND v.auditStatus = 2 AND v.privacy = 0 ORDER BY v.hotScore DESC")
    fun findHotVideos(pageable: Pageable): Page<Video>

    /**
     * 查询用户已审核通过且未删除的视频列表（作品Tab）
     * status != 4 (未删除) AND audit_status = 2 (通过)
     */
    @Query("SELECT v FROM Video v WHERE v.userId = :userId AND v.status != 4 AND v.auditStatus = 2 ORDER BY v.createdAt DESC")
    fun findApprovedVideosByUserId(@Param("userId") userId: Long, pageable: Pageable): Page<Video>

    /**
     * 查询待审核或审核被拒绝的视频列表（审核Tab）
     * audit_status = 0 (待审核) OR audit_status = 3 (拒绝)
     * status != 4 (排除已删除的视频)
     */
    @Query("SELECT v FROM Video v WHERE (v.auditStatus = 0 OR v.auditStatus = 3) AND v.status != 4 ORDER BY v.createdAt DESC")
    fun findPendingOrRejectedVideos(pageable: Pageable): Page<Video>

    /**
     * 根据视频ID列表查询已审核通过的视频（用于点赞/收藏视频列表）
     */
    @Query("SELECT v FROM Video v WHERE v.id IN :videoIds AND v.status = 2 AND v.auditStatus = 2")
    fun findApprovedVideosByIdIn(@Param("videoIds") videoIds: List<Long>): List<Video>

    /**
     * 查询已审核通过且未删除的视频（用于全量同步到 Elasticsearch）
     * status != 4 (未删除) AND audit_status = 2 (通过)
     */
    @Query("SELECT v FROM Video v WHERE v.status != 4 AND v.auditStatus = 2 ORDER BY v.id ASC")
    fun findApprovedPublicVideosForSync(pageable: Pageable): Page<Video>

    /**
     * 查询最近更新的视频（用于增量同步）
     */
    fun findByUpdatedAtAfter(updatedAt: java.time.LocalDateTime, pageable: Pageable): Page<Video>
}
