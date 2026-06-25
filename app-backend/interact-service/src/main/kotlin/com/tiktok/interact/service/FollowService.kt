package com.tiktok.interact.service

import com.tiktok.interact.entity.Follow
import com.tiktok.interact.repository.FollowRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.context.ApplicationEventPublisher

/**
 * 关注服务：将远端 user-service 的计数更新以异步方式执行，避免阻塞主请求线程。
 */
@Service
open class FollowService(
    private val followRepository: FollowRepository,
    private val asyncUserCountUpdater: AsyncUserCountUpdater,
    private val eventPublisher: ApplicationEventPublisher
) {
    private val logger = LoggerFactory.getLogger(FollowService::class.java)

    @Transactional
    open fun followUser(followerId: Long, followingId: Long) {
        if (followerId == followingId) {
            throw IllegalArgumentException("cannot follow yourself")
        }
        val existing = followRepository.findByUserIdAndFollowUserId(followerId, followingId)
        if (existing != null) {
            logger.debug("already followed: $followerId -> $followingId")
            return
        }
        val follow = Follow(userId = followerId, followUserId = followingId)
        try {
            followRepository.save(follow)
        } catch (e: DataIntegrityViolationException) {
            // 可能因为并发导致重复插入，忽略即可（已存在的关注）
            logger.debug("concurrent insert detected, treat as already followed: $followerId -> $followingId")
            return
        }

        // 将远端计数更新异步化，主请求立即返回
        try {
            asyncUserCountUpdater.incrementCounts(followerId, followingId)
        } catch (e: Exception) {
            logger.error("failed to schedule async incrementCounts", e)
        }

        // 发布关注事件
        try {
            eventPublisher.publishEvent(com.tiktok.interact.event.FollowStatusChangedEvent(
                followerId, followingId, com.tiktok.interact.event.FollowAction.FOLLOW))
        } catch (e: Exception) {
            logger.error("failed to publish follow event", e)
        }
    }

    @Transactional
    open fun unfollowUser(followerId: Long, followingId: Long) {
        val deleted = followRepository.deleteByUserIdAndFollowUserId(followerId, followingId)
        if (deleted > 0) {
            try {
                asyncUserCountUpdater.decrementCounts(followerId, followingId)
            } catch (e: Exception) {
                logger.error("failed to schedule async decrementCounts", e)
            }

            // 发布取消关注事件
            try {
                eventPublisher.publishEvent(com.tiktok.interact.event.FollowStatusChangedEvent(
                    followerId, followingId, com.tiktok.interact.event.FollowAction.UNFOLLOW))
            } catch (e: Exception) {
                logger.error("failed to publish unfollow event", e)
            }
        }
    }

    /**
     * 检查 followerId 是否关注 followingId
     */
    open fun existsFollow(followerId: Long, followingId: Long): Boolean {
        return followRepository.findByUserIdAndFollowUserId(followerId, followingId) != null
    }

    /**
     * 获取用户的关注列表
     */
    open fun getFollowingUsers(userId: Long): List<Long> {
        return followRepository.findByUserId(userId).map { it.followUserId }
    }

    /**
     * 获取用户的粉丝列表
     */
    open fun getFollowerUsers(userId: Long): List<Long> {
        return followRepository.findByFollowUserId(userId).map { it.userId }
    }

    /**
     * 获取用户的互关列表（相互关注的用户）
     */
    open fun getMutualFollowUsers(userId: Long): List<Long> {
        val following = getFollowingUsers(userId)
        val followers = getFollowerUsers(userId)
        return following.filter { followers.contains(it) }
    }

    /**
     * 获取用户的所有相关用户（关注+粉丝+互关，按关系类型分组）
     */
    open fun getAllRelatedUsers(userId: Long): Map<String, List<Long>> {
        val following = getFollowingUsers(userId)
        val followers = getFollowerUsers(userId)
        val mutual = following.filter { followers.contains(it) }

        return mapOf(
            "following" to following,
            "followers" to followers,
            "mutual" to mutual
        )
    }
}

