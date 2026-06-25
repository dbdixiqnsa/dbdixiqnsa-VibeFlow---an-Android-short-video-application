package com.tiktok.user.repository

import com.tiktok.user.entity.Comment
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

/**
 * 评论数据访问接口
 */
@Repository
interface CommentRepository : JpaRepository<Comment, Long> {

    /**
     * 查询视频的顶级评论列表（分页）
     * 只查询 parent_id = 0 的评论，并按创建时间倒序
     */
    @Query("SELECT c FROM Comment c WHERE c.videoId = :videoId AND c.parentId = 0 AND c.status = 1 ORDER BY c.createdAt DESC")
    fun findTopLevelCommentsByVideoId(@Param("videoId") videoId: Long, pageable: Pageable): Page<Comment>

    /**
     * 查询顶级评论的数量
     */
    @Query("SELECT COUNT(c) FROM Comment c WHERE c.videoId = :videoId AND c.parentId = 0 AND c.status = 1")
    fun countTopLevelCommentsByVideoId(@Param("videoId") videoId: Long): Long

    /**
     * 查询评论的回复列表
     * 查询 parent_id 等于指定评论ID的所有回复
     */
    @Query("SELECT c FROM Comment c WHERE c.parentId = :parentId AND c.status = 1 ORDER BY c.createdAt ASC")
    fun findRepliesByParentId(@Param("parentId") parentId: Long): List<Comment>

    /**
     * 查询评论的回复数量
     */
    @Query("SELECT COUNT(c) FROM Comment c WHERE c.parentId = :parentId AND c.status = 1")
    fun countRepliesByParentId(@Param("parentId") parentId: Long): Long

    /**
     * 查询用户的所有评论
     */
    @Query("SELECT c FROM Comment c WHERE c.userId = :userId ORDER BY c.createdAt DESC")
    fun findByUserId(@Param("userId") userId: Long, pageable: Pageable): Page<Comment>

    /**
     * 查询视频的所有评论（包括回复）
     */
    @Query("SELECT c FROM Comment c WHERE c.videoId = :videoId AND c.status = 1 ORDER BY c.createdAt DESC")
    fun findAllByVideoId(@Param("videoId") videoId: Long, pageable: Pageable): Page<Comment>

    /**
     * 删除评论（软删除，设置 status = 0）
     */
    @Modifying
    @Query("UPDATE Comment c SET c.status = 0 WHERE c.id = :commentId")
    fun softDeleteById(@Param("commentId") commentId: Long): Int

    /**
     * 增加评论点赞数
     */
    @Modifying
    @Query("UPDATE Comment c SET c.likeCount = c.likeCount + 1 WHERE c.id = :commentId")
    fun incrementLikeCount(@Param("commentId") commentId: Long): Int

    /**
     * 减少评论点赞数
     */
    @Modifying
    @Query(value = "UPDATE comment SET like_count = CASE WHEN like_count > 0 THEN like_count - 1 ELSE 0 END WHERE id = :commentId", nativeQuery = true)
    fun decrementLikeCount(@Param("commentId") commentId: Long): Int

    /**
     * 增加评论回复数
     */
    @Modifying
    @Query("UPDATE Comment c SET c.replyCount = c.replyCount + 1 WHERE c.id = :commentId")
    fun incrementReplyCount(@Param("commentId") commentId: Long): Int

    /**
     * 减少评论回复数
     */
    @Modifying
    @Query(value = "UPDATE comment SET reply_count = CASE WHEN reply_count > 0 THEN reply_count - 1 ELSE 0 END WHERE id = :commentId", nativeQuery = true)
    fun decrementReplyCount(@Param("commentId") commentId: Long): Int

    /**
     * 根据评论ID列表批量查询评论
     */
    @Query("SELECT c FROM Comment c WHERE c.id IN :ids AND c.status = 1 ORDER BY c.createdAt ASC")
    fun findByIdIn(@Param("ids") ids: List<Long>): List<Comment>
}
