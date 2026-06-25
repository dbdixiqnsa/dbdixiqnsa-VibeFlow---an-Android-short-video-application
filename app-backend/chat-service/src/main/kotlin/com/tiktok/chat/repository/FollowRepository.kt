package com.tiktok.chat.repository

import com.tiktok.chat.entity.Follow
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/**
 * 关注数据访问层
 */
@Repository
interface FollowRepository : JpaRepository<Follow, Long> {

    /**
     * 检查是否已关注
     */
    fun existsByUserIdAndFollowUserId(userId: Long, followUserId: Long): Boolean

    /**
     * 根据用户ID查找关注列表
     */
    fun findByUserId(userId: Long): List<Follow>

    /**
     * 根据被关注用户ID查找粉丝列表
     */
    fun findByFollowUserId(followUserId: Long): List<Follow>

    /**
     * 统计用户关注数
     */
    fun countByUserId(userId: Long): Long

    /**
     * 统计用户粉丝数
     */
    fun countByFollowUserId(followUserId: Long): Long
}