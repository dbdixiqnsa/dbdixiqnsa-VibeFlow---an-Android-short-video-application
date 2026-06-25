package com.tiktok.user.repository

import com.tiktok.user.entity.Like
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 点赞数据访问接口
 */
@Repository
interface LikeRepository : JpaRepository<Like, Long> {

    /**
     * 查询用户的点赞列表
     */
    @Query("SELECT l FROM Like l WHERE l.userId = :userId ORDER BY l.createdAt DESC")
    fun findByUserId(@Param("userId") userId: Long, pageable: Pageable): Page<Like>

    /**
     * 查询用户点赞的视频ID列表
     */
    @Query("SELECT l.videoId FROM Like l WHERE l.userId = :userId")
    fun findVideoIdsByUserId(@Param("userId") userId: Long): List<Long>

    /**
     * 检查用户是否点赞过视频
     */
    fun existsByUserIdAndVideoId(userId: Long, videoId: Long): Boolean

    /**
     * 根据用户ID和视频ID查找点赞记录
     */
    fun findByUserIdAndVideoId(userId: Long, videoId: Long): Like?
}
