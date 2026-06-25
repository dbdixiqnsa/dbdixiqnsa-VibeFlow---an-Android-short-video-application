package com.tiktok.user.repository

import com.tiktok.user.entity.Favorite
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 收藏数据访问接口
 */
@Repository
interface FavoriteRepository : JpaRepository<Favorite, Long> {

    /**
     * 查询用户的收藏列表
     */
    @Query("SELECT f FROM Favorite f WHERE f.userId = :userId ORDER BY f.createdAt DESC")
    fun findByUserId(@Param("userId") userId: Long, pageable: Pageable): Page<Favorite>

    /**
     * 查询用户收藏的视频ID列表
     */
    @Query("SELECT f.videoId FROM Favorite f WHERE f.userId = :userId")
    fun findVideoIdsByUserId(@Param("userId") userId: Long): List<Long>

    /**
     * 检查用户是否收藏过视频
     */
    fun existsByUserIdAndVideoId(userId: Long, videoId: Long): Boolean

    /**
     * 根据用户ID和视频ID查找收藏记录
     */
    fun findByUserIdAndVideoId(userId: Long, videoId: Long): Favorite?
}
