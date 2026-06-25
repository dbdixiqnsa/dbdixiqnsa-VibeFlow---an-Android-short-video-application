package com.tiktok.user.document

import com.fasterxml.jackson.annotation.JsonFormat
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import java.time.LocalDateTime

/**
 * Elasticsearch 视频文档模型
 * 用于存储视频的搜索索引数据
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class VideoDocument(
    /** 视频ID */
    val id: Long,

    /** 发布者用户ID */
    val userId: Long,

    /** 发布者昵称（支持按昵称搜索） */
    val nickname: String,

    /** 视频标题（分词搜索，权重最高） */
    val title: String,

    /** 视频描述（分词搜索） */
    val description: String? = null,

    /** 视频标签（JSON数组格式，分词搜索） */
    val tags: String? = null,

    /** 封面URL */
    val cover: String? = null,

    /** 视频URL */
    val videoUrl: String,

    /** 视频时长（秒） */
    val duration: Long = 0,

    /** 播放量 */
    val viewCount: Long = 0,

    /** 点赞数 */
    val likeCount: Long = 0,

    /** 评论数 */
    val commentCount: Long = 0,

    /** 分享数 */
    val shareCount: Long = 0,

    /** 收藏数 */
    val favoriteCount: Long = 0,

    /** 热度分（用于排序） */
    val hotScore: Double = 0.0,

    /** 隐私设置：0-公开，1-仅关注者，2-私密 */
    val privacy: Int = 0,

    /** 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除 */
    val status: Int = 1,

    /** 审核状态：0-待审核, 1-审核中, 2-通过, 3-拒绝 */
    val auditStatus: Int = 0,

    /** 创建时间戳 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    val createdAt: LocalDateTime? = null,

    /** 更新时间戳 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    val updatedAt: LocalDateTime? = null
) {
    companion object {
        const val INDEX_NAME = "tiktok_videos"

        /**
         * 从 Video 实体创建文档
         */
        fun fromVideo(
            video: com.tiktok.user.entity.Video,
            nickname: String
        ): VideoDocument {
            return VideoDocument(
                id = video.id,
                userId = video.userId,
                nickname = nickname,
                title = video.title,
                description = video.description,
                tags = video.tags,
                cover = video.cover,
                videoUrl = video.videoUrl,
                duration = video.duration,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                shareCount = video.shareCount,
                favoriteCount = video.favoriteCount,
                hotScore = video.hotScore.toDouble(),
                privacy = video.privacy,
                status = video.status,
                auditStatus = video.auditStatus,
                createdAt = video.createdAt,
                updatedAt = video.updatedAt
            )
        }
    }
}
