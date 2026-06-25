package com.tiktok.user.repository

import com.tiktok.user.entity.User
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import java.util.*

/**
 * 用户仓储接口
 */
@Repository
interface UserRepository : JpaRepository<User, Long> {

    /**
     * 根据用户名查找用户
     */
    fun findByUsername(username: String): Optional<User>

    /**
     * 根据邮箱查找用户
     */
    fun findByEmail(email: String): Optional<User>

    /**
     * 根据手机号查找用户
     */
    fun findByPhone(phone: String): Optional<User>

    /**
     * 根据用户名或邮箱查找用户（用于登录）
     */
    @Query("SELECT u FROM User u WHERE u.username = :usernameOrEmail OR u.email = :usernameOrEmail")
    fun findByUsernameOrEmail(@Param("usernameOrEmail") usernameOrEmail: String): Optional<User>

    /**
     * 检查用户名是否存在
     */
    fun existsByUsername(username: String): Boolean

    /**
     * 检查邮箱是否存在
     */
    fun existsByEmail(email: String): Boolean

    /**
     * 检查手机号是否存在
     */
    fun existsByPhone(phone: String): Boolean

    /**
     * 更新用户关注数
     */
    @Modifying
    @Query("UPDATE User u SET u.followCount = u.followCount + 1 WHERE u.id = :userId")
    fun incrementFollowCount(@Param("userId") userId: Long): Int

    /**
     * 更新用户粉丝数
     */
    @Modifying
    @Query("UPDATE User u SET u.followerCount = u.followerCount + 1 WHERE u.id = :userId")
    fun incrementFollowerCount(@Param("userId") userId: Long): Int

    /**
     * 减少用户关注数
     */
    @Modifying
    @Query("UPDATE User u SET u.followCount = u.followCount - 1 WHERE u.id = :userId AND u.followCount > 0")
    fun decrementFollowCount(@Param("userId") userId: Long): Int

    /**
     * 减少用户粉丝数
     */
    @Modifying
    @Query("UPDATE User u SET u.followerCount = u.followerCount - 1 WHERE u.id = :userId AND u.followerCount > 0")
    fun decrementFollowerCount(@Param("userId") userId: Long): Int

    /**
     * 更新用户视频数
     */
    @Modifying
    @Query("UPDATE User u SET u.videoCount = u.videoCount + 1 WHERE u.id = :userId")
    fun incrementVideoCount(@Param("userId") userId: Long): Int

    /**
     * 更新用户获赞数
     */
    @Modifying
    @Query("UPDATE User u SET u.likeCount = u.likeCount + 1 WHERE u.id = :userId")
    fun incrementLikeCount(@Param("userId") userId: Long): Int

    /**
     * 减少用户视频数
     */
    @Modifying
    @Query("UPDATE User u SET u.videoCount = u.videoCount - 1 WHERE u.id = :userId AND u.videoCount > 0")
    fun decrementVideoCount(@Param("userId") userId: Long): Int

    /**
     * 减少用户获赞数（每次减1）
     */
    @Modifying
    @Query("UPDATE User u SET u.likeCount = u.likeCount - 1 WHERE u.id = :userId AND u.likeCount > 0")
    fun decrementLikeCount(@Param("userId") userId: Long): Int

    /**
     * 减少用户获赞数（指定数量）
     */
    @Modifying
    @Query("UPDATE User u SET u.likeCount = u.likeCount - :count WHERE u.id = :userId AND u.likeCount >= :count")
    fun decrementLikeCountBy(@Param("userId") userId: Long, @Param("count") count: Long): Int

    /**
     * 根据状态查找用户
     */
    fun findByStatus(status: Int): List<User>

    /**
     * 查找活跃用户（状态为正常）
     */
    fun findByStatusOrderByCreatedAtDesc(status: Int = 1): List<User>

    /**
     * 根据用户名模糊搜索
     */
    @Query("SELECT u FROM User u WHERE u.username LIKE %:keyword% AND u.status = 1")
    fun findByUsernameContaining(@Param("keyword") keyword: String): List<User>

    /**
     * 根据昵称模糊搜索
     */
    @Query("SELECT u FROM User u WHERE u.nickname LIKE %:keyword% AND u.status = 1")
    fun findByNicknameContaining(@Param("keyword") keyword: String): List<User>

    /**
     * 综合搜索用户
     */
    @Query("SELECT u FROM User u WHERE (u.username LIKE %:keyword% OR u.nickname LIKE %:keyword%) AND u.status = 1 ORDER BY u.followerCount DESC")
    fun searchUsers(@Param("keyword") keyword: String): List<User>

    /**
     * 查询指定用户关注的用户ID列表（用于在搜索结果中过滤已关注用户）
     */
    @Query(value = "SELECT f.follow_user_id FROM follows f WHERE f.user_id = :userId", nativeQuery = true)
    fun findFollowingIdsByUserId(@Param("userId") userId: Long): List<Long>

    /**
     * 计算用户的互关数（相互关注的用户数量）
     * 互关指：用户A关注了用户B，且用户B也关注了用户A
     */
    @Query("SELECT COUNT(DISTINCT f1.follow_user_id) FROM follows f1 INNER JOIN follows f2 ON f1.user_id = f2.follow_user_id AND f1.follow_user_id = f2.user_id WHERE f1.user_id = :userId", nativeQuery = true)
    fun countMutualFollows(@Param("userId") userId: Long): Long
}
