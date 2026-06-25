package com.tiktok.user.entity

import org.hibernate.annotations.CreationTimestamp
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 视频行为实体（用于收藏等功能）
 */
@Entity
@Table(name = "video_behaviors", indexes = [
    Index(name = "idx_user_id", columnList = "user_id"),
    Index(name = "idx_video_id", columnList = "video_id"),
    Index(name = "idx_user_video_behavior", columnList = "user_id, video_id, behavior_type")
])
class VideoBehavior {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "video_id", nullable = false)
    var videoId: Long = 0

    @Column(name = "behavior_type", nullable = false)
    var behaviorType: Int = 0  // 1=watch, 2=like, 3=collect/favorite

    @Column(name = "watch_duration")
    var watchDuration: Int = 0

    @Column(name = "watch_progress", precision = 5, scale = 4)
    var watchProgress: Double = 0.0

    @Column(name = "is_completed")
    var isCompleted: Int = 0

    @Column(name = "session_id", length = 100)
    var sessionId: String? = null

    @Column(name = "source", length = 50)
    var source: String? = null

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()
}
