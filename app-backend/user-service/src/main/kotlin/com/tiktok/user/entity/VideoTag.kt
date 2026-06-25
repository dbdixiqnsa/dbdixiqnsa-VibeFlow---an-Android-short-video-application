package com.tiktok.user.entity

import javax.persistence.*
import java.time.LocalDateTime

/**
 * 视频标签表实体
 */
@Entity
@Table(name = "video_tags")
class VideoTag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0

    @Column(name = "tag_name", nullable = false, unique = true, length = 50)
    var tagName: String = ""

    @Column(name = "tag_category", length = 50)
    var tagCategory: String? = null

    @Column(name = "usage_count")
    var usageCount: Int = 0

    @Column(name = "hot_level")
    var hotLevel: Int = 0

    @Column(name = "is_system")
    var isSystem: Int = 1

    @Column(name = "created_at")
    var createdAt: LocalDateTime? = null

    @Column(name = "updated_at")
    var updatedAt: LocalDateTime? = null
}
