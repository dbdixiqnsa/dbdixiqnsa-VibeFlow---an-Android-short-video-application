package com.tiktok.user.entity

import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 视频观看记录实体
 * 对应数据库 video_watches 表
 */
@Entity
@Table(name = "video_watches", indexes = [
    Index(name = "idx_user_id", columnList = "user_id"),
    Index(name = "idx_video_id", columnList = "video_id"),
    Index(name = "idx_user_video", columnList = "user_id, video_id"),
    Index(name = "idx_last_watch_time", columnList = "last_watch_time")
])
class VideoWatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "video_id", nullable = false)
    var videoId: Long = 0

    @Column(name = "watch_duration")
    var watchDuration: Int = 0

    @Column(name = "is_completed")
    var isCompleted: Int = 0

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()

    @Column(name = "last_watch_time")
    var lastWatchTime: LocalDateTime = LocalDateTime.now()
}
