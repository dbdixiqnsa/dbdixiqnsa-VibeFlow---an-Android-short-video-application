package com.tiktok.user.entity

import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.math.BigDecimal
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 视频实体类
 */
@Entity
@Table(name = "videos", indexes = [
    Index(name = "idx_user_id", columnList = "user_id"),
    Index(name = "idx_created_at", columnList = "created_at"),
    Index(name = "idx_status", columnList = "status"),
    Index(name = "idx_audit_status", columnList = "audit_status"),
    Index(name = "idx_category_id", columnList = "category_id"),
    Index(name = "idx_hot_score", columnList = "hot_score"),
    Index(name = "idx_like_count", columnList = "like_count"),
    Index(name = "idx_view_count", columnList = "view_count")
])
class Video() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "title", nullable = false, length = 255)
    lateinit var title: String

    @Column(name = "description", columnDefinition = "TEXT")
    var description: String? = null

    @Column(name = "cover", length = 255)
    var cover: String? = null

    @Column(name = "video_url", nullable = false, length = 255)
    lateinit var videoUrl: String

    @Column(name = "duration", nullable = false)
    var duration: Long = 0 // 视频时长（秒）

    @Column(name = "size", nullable = false)
    var size: Long = 0 // 文件大小（字节）

    @Column(name = "width", nullable = false)
    var width: Int = 0

    @Column(name = "height", nullable = false)
    var height: Int = 0

    @Column(name = "fps", nullable = false)
    var fps: Int = 0

    @Column(name = "bitrate", nullable = false)
    var bitrate: Long = 0

    @Column(name = "format", nullable = false, length = 20)
    var format: String = "mp4"

    @Column(name = "tags", columnDefinition = "JSON")
    var tags: String? = null // JSON数组格式

    @Column(name = "privacy")
    var privacy: Int = 0 // 0-公开，1-仅关注者，2-私密

    @Column(name = "status")
    var status: Int = 1 // 0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除

    @Column(name = "audit_status")
    var auditStatus: Int = 0 // 0-待审核, 1-审核中, 2-通过, 3-拒绝

    @Column(name = "audit_time")
    var auditTime: LocalDateTime? = null

    @Column(name = "audit_admin_id")
    var auditAdminId: Long? = null

    @Column(name = "audit_reason", length = 500)
    var auditReason: String? = null

    @Column(name = "recommend_weight", precision = 5, scale = 2)
    var recommendWeight: BigDecimal = BigDecimal("1.00")

    @Column(name = "hot_score", precision = 10, scale = 2)
    var hotScore: BigDecimal = BigDecimal("0.00")

    @Column(name = "rate_limit_level", precision = 3, scale = 1)
    var rateLimitLevel: BigDecimal = BigDecimal("1.0")

    @Column(name = "initial_weight", precision = 5, scale = 2)
    var initialWeight: BigDecimal = BigDecimal("1.00")

    @Column(name = "quality_score", precision = 5, scale = 2)
    var qualityScore: BigDecimal = BigDecimal("50.00")

    @Column(name = "category_id")
    var categoryId: Long? = null

    @Column(name = "creator_level")
    var creatorLevel: Int = 0

    @Column(name = "total_watch_time")
    var totalWatchTime: Long = 0

    @Column(name = "avg_watch_ratio", precision = 5, scale = 4)
    var avgWatchRatio: BigDecimal = BigDecimal("0.0000")

    @Column(name = "view_count")
    var viewCount: Long = 0

    @Column(name = "like_count")
    var likeCount: Long = 0

    @Column(name = "comment_count")
    var commentCount: Long = 0

    @Column(name = "share_count")
    var shareCount: Long = 0

    @Column(name = "favorite_count")
    var favoriteCount: Long = 0

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        id: Long = 0,
        userId: Long,
        title: String,
        description: String? = null,
        videoUrl: String,
        cover: String? = null,
        duration: Long = 0,
        size: Long = 0,
        width: Int = 0,
        height: Int = 0,
        fps: Int = 0,
        bitrate: Long = 0,
        format: String = "mp4",
        tags: String? = null,
        privacy: Int = 0,
        status: Int = 1,
        auditStatus: Int = 0,
        recommendWeight: BigDecimal = BigDecimal("1.00"),
        hotScore: BigDecimal = BigDecimal("0.00"),
        qualityScore: BigDecimal = BigDecimal("50.00"),
        categoryId: Long? = null,
        creatorLevel: Int = 0,
        viewCount: Long = 0,
        likeCount: Long = 0,
        commentCount: Long = 0,
        shareCount: Long = 0,
        favoriteCount: Long = 0,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.userId = userId
        this.title = title
        this.description = description
        this.videoUrl = videoUrl
        this.cover = cover
        this.duration = duration
        this.size = size
        this.width = width
        this.height = height
        this.fps = fps
        this.bitrate = bitrate
        this.format = format
        this.tags = tags
        this.privacy = privacy
        this.status = status
        this.auditStatus = auditStatus
        this.recommendWeight = recommendWeight
        this.hotScore = hotScore
        this.qualityScore = qualityScore
        this.categoryId = categoryId
        this.creatorLevel = creatorLevel
        this.viewCount = viewCount
        this.likeCount = likeCount
        this.commentCount = commentCount
        this.shareCount = shareCount
        this.favoriteCount = favoriteCount
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }

    /**
     * 获取状态描述
     */
    fun getStatusDescription(): String {
        return when (status) {
            0 -> "上传中"
            1 -> "处理中"
            2 -> "已完成"
            3 -> "处理失败"
            4 -> "已删除"
            else -> "未知"
        }
    }

    /**
     * 获取审核状态描述
     */
    fun getAuditStatusDescription(): String {
        return when (auditStatus) {
            0 -> "待审核"
            1 -> "审核中"
            2 -> "通过"
            3 -> "拒绝"
            else -> "未知"
        }
    }

    /**
     * 获取隐私设置描述
     */
    fun getPrivacyDescription(): String {
        return when (privacy) {
            0 -> "公开"
            1 -> "仅关注者"
            2 -> "私密"
            else -> "公开"
        }
    }
}
