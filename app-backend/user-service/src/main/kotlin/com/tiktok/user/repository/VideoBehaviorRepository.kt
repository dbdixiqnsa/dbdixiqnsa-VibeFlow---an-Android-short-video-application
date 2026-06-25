package com.tiktok.user.repository

import com.tiktok.user.entity.VideoBehavior
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 视频行为数据访问接口
 */
@Repository
interface VideoBehaviorRepository : JpaRepository<VideoBehavior, Long> {

    /**
     * 查询用户的收藏列表（behavior_type = 3 表示收藏）
     */
    @Query("SELECT vb FROM VideoBehavior vb WHERE vb.userId = :userId AND vb.behaviorType = 3 ORDER BY vb.createdAt DESC")
    fun findCollectedByUserId(@Param("userId") userId: Long, pageable: Pageable): Page<VideoBehavior>

    /**
     * 查询用户收藏的视频ID列表
     */
    @Query("SELECT vb.videoId FROM VideoBehavior vb WHERE vb.userId = :userId AND vb.behaviorType = 3")
    fun findCollectedVideoIdsByUserId(@Param("userId") userId: Long): List<Long>

    /**
     * 检查用户是否收藏过视频
     */
    fun existsByUserIdAndVideoIdAndBehaviorType(userId: Long, videoId: Long, behaviorType: Int): Boolean

    /**
     * 根据用户ID、视频ID和行为类型查找记录
     */
    fun findByUserIdAndVideoIdAndBehaviorType(userId: Long, videoId: Long, behaviorType: Int): VideoBehavior?
}
