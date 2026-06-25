package com.tiktok.user.entity

import org.hibernate.annotations.CreationTimestamp
import java.time.LocalDateTime
import javax.persistence.*

/**
 * 收藏实体
 */
@Entity
@Table(name = "favorites", indexes = [
    Index(name = "idx_user_id", columnList = "user_id"),
    Index(name = "idx_video_id", columnList = "video_id"),
    Index(name = "idx_user_video", columnList = "user_id, video_id", unique = true)
])
class Favorite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "video_id", nullable = false)
    var videoId: Long = 0

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()
}
