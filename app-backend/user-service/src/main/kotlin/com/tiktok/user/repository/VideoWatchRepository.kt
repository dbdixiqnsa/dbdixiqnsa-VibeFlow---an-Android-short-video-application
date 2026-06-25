package com.tiktok.user.repository

import com.tiktok.user.entity.VideoWatch
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 视频观看记录数据访问接口
 */
@Repository
interface VideoWatchRepository : JpaRepository<VideoWatch, Long> {

    /**
     * 查询用户的观看历史（按最后观看时间倒序，分页）
     * 使用 DISTINCT 确保每个视频只返回一条记录（取最后观看的那条）
     */
    @Query("SELECT vw FROM VideoWatch vw WHERE vw.userId = :userId AND vw.id IN " +
           "(SELECT MAX(vw2.id) FROM VideoWatch vw2 WHERE vw2.userId = :userId GROUP BY vw2.videoId) " +
           "ORDER BY vw.lastWatchTime DESC")
    fun findWatchHistoryByUserId(@Param("userId") userId: Long, pageable: Pageable): Page<VideoWatch>

    /**
     * 统计用户观看过的视频总数
     */
    @Query("SELECT COUNT(DISTINCT vw.videoId) FROM VideoWatch vw WHERE vw.userId = :userId")
    fun countDistinctByUserId(@Param("userId") userId: Long): Long

    /**
     * 查询用户对指定视频的观看记录
     */
    fun findByUserIdAndVideoId(userId: Long, videoId: Long): VideoWatch?

    /**
     * 检查用户是否观看过指定视频
     */
    fun existsByUserIdAndVideoId(userId: Long, videoId: Long): Boolean

    /**
     * 查询用户观看过的视频ID列表（不重复）
     */
    @Query("SELECT DISTINCT vw.videoId FROM VideoWatch vw WHERE vw.userId = :userId")
    fun findDistinctVideoIdsByUserId(@Param("userId") userId: Long): List<Long>

    /**
     * 查询用户的所有观看记录
     */
    fun findByUserId(userId: Long): List<VideoWatch>
}
