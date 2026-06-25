package com.tiktok.user.repository

import com.tiktok.user.entity.BlacklistEntity
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 黑名单 Repository
 */
@Repository
interface BlacklistRepository : JpaRepository<BlacklistEntity, Long> {

    /**
     * 查询用户拉黑的所有用户ID列表
     */
    @Query("SELECT b.blockedUserId FROM BlacklistEntity b WHERE b.userId = :userId")
    fun findBlockedUserIdsByUserId(@Param("userId") userId: Long): List<Long>

    /**
     * 查询指定用户是否在黑名单中
     */
    @Query("SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END FROM BlacklistEntity b WHERE b.userId = :userId AND b.blockedUserId = :blockedUserId")
    fun existsByUserIdAndBlockedUserId(@Param("userId") userId: Long, @Param("blockedUserId") blockedUserId: Long): Boolean

    /**
     * 删除拉黑记录
     */
    fun deleteByUserIdAndBlockedUserId(userId: Long, blockedUserId: Long)
}
