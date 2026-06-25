package com.tiktok.interact.repository

import com.tiktok.interact.entity.Follow
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface FollowRepository : JpaRepository<Follow, Long> {
    fun findByUserIdAndFollowUserId(userId: Long, followUserId: Long): Follow?
    fun deleteByUserIdAndFollowUserId(userId: Long, followUserId: Long): Long

    // 获取用户的关注列表
    fun findByUserId(userId: Long): List<Follow>

    // 获取用户的粉丝列表
    fun findByFollowUserId(followUserId: Long): List<Follow>
}

