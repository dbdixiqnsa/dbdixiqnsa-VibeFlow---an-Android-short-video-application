package com.tiktok.user.entity

import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 评论实体类
 * 对应数据库 comments 表
 */
@Entity
@Table(name = "comments", indexes = [
    Index(name = "idx_video_id", columnList = "video_id"),
    Index(name = "idx_user_id", columnList = "user_id"),
    Index(name = "idx_parent_id", columnList = "parent_id"),
    Index(name = "idx_created_at", columnList = "created_at")
])
class Comment() {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long = 0

    @Column(name = "video_id", nullable = false)
    var videoId: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    lateinit var content: String

    @Column(name = "parent_id")
    var parentId: Long = 0  // 0表示顶级评论，非0表示回复评论

    @Column(name = "reply_to_user_id")
    var replyToUserId: Long? = null  // 回复目标用户ID

    @Column(name = "like_count")
    var likeCount: Long = 0

    @Column(name = "reply_count")
    var replyCount: Long = 0

    @Column(name = "status")
    var status: Int = 1  // 0-已删除，1-正常显示，2-已隐藏

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        id: Long = 0,
        videoId: Long,
        userId: Long,
        content: String,
        parentId: Long = 0,
        replyToUserId: Long? = null,
        likeCount: Long = 0,
        replyCount: Long = 0,
        status: Int = 1,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.videoId = videoId
        this.userId = userId
        this.content = content
        this.parentId = parentId
        this.replyToUserId = replyToUserId
        this.likeCount = likeCount
        this.replyCount = replyCount
        this.status = status
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }

    /**
     * 判断是否为顶级评论
     */
    fun isTopLevel(): Boolean = parentId == 0L

    /**
     * 判断是否为回复评论
     */
    fun isReply(): Boolean = parentId != 0L
}
