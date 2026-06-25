package com.tiktok.chat.entity

import java.time.LocalDateTime
import javax.persistence.*

/**
 * 用户在线状态实体类
 */
@Entity
@Table(name = "online_status", indexes = [
    Index(name = "idx_user_status", columnList = "user_id"),
    Index(name = "idx_status_time", columnList = "status, last_seen DESC")
])
data class OnlineStatus(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "user_id", nullable = false, unique = true)
    val userId: Long,

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    val status: OnlineStatusType = OnlineStatusType.OFFLINE,

    @Column(name = "last_seen", nullable = false)
    val lastSeen: LocalDateTime = LocalDateTime.now(),

    @Column(name = "device_info")
    val deviceInfo: String? = null, // 设备信息，如"Android 12", "iOS 15"

    @Column(name = "client_version")
    val clientVersion: String? = null, // 客户端版本

    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(name = "updated_at", nullable = false)
    val updatedAt: LocalDateTime = LocalDateTime.now()
) {
    // 更新在线状态
    fun updateStatus(newStatus: OnlineStatusType, deviceInfo: String? = null): OnlineStatus {
        return this.copy(
            status = newStatus,
            lastSeen = LocalDateTime.now(),
            deviceInfo = deviceInfo ?: this.deviceInfo,
            updatedAt = LocalDateTime.now()
        )
    }

    // 检查是否在线
    fun isOnline(): Boolean {
        return status == OnlineStatusType.ONLINE
    }

    // 检查是否最近在线（用于显示"刚刚"、"5分钟前"等）
    fun getTimeAgoDescription(): String {
        val now = LocalDateTime.now()
        val minutes = java.time.Duration.between(lastSeen, now).toMinutes()

        return when {
            minutes < 1 -> "刚刚在线"
            minutes < 60 -> "${minutes}分钟前在线"
            minutes < 1440 -> "${minutes / 60}小时前在线"
            else -> "${minutes / 1440}天前在线"
        }
    }
}

enum class OnlineStatusType {
    ONLINE,     // 在线
    OFFLINE,    // 离线
    AWAY        // 离开
}