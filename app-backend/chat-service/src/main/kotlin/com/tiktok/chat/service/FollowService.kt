package com.tiktok.chat.service

import com.tiktok.chat.entity.Follow
import com.tiktok.chat.repository.FollowRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 关注关系服务
 */
@Service
open class FollowService(
    private val followRepository: FollowRepository
) {

    private val logger = LoggerFactory.getLogger(FollowService::class.java)

    /**
     * 检查用户A是否关注用户B
     */
    fun isFollowing(followerId: Long, followingId: Long): Boolean {
        return followRepository.existsByUserIdAndFollowUserId(followerId, followingId)
    }

    /**
     * 检查用户A和用户B是否互关
     */
    fun isMutualFollow(userId1: Long, userId2: Long): Boolean {
        return isFollowing(userId1, userId2) && isFollowing(userId2, userId1)
    }

    /**
     * 获取用户的关注列表
     */
    fun getFollowing(userId: Long): List<Long> {
        return followRepository.findByUserId(userId).map { it.followUserId }
    }

    /**
     * 获取用户的粉丝列表
     */
    fun getFollowers(userId: Long): List<Long> {
        return followRepository.findByFollowUserId(userId).map { it.userId }
    }

    /**
     * 获取用户关注数
     */
    fun getFollowingCount(userId: Long): Long {
        return followRepository.countByUserId(userId)
    }

    /**
     * 获取用户粉丝数
     */
    fun getFollowerCount(userId: Long): Long {
        return followRepository.countByFollowUserId(userId)
    }
}