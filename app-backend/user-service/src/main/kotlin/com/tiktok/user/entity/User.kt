package com.tiktok.user.entity

import javax.persistence.*
import javax.validation.constraints.Email
import javax.validation.constraints.NotBlank
import javax.validation.constraints.Size
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.UpdateTimestamp
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 用户实体类
 */
@Entity
@Table(name = "users", indexes = [
    Index(name = "idx_username", columnList = "username"),
    Index(name = "idx_email", columnList = "email"),
    Index(name = "idx_phone", columnList = "phone"),
    Index(name = "idx_created_at", columnList = "created_at")
])
class User() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long = 0

    @field:NotBlank(message = "用户名不能为空")
    @field:Size(min = 3, max = 12, message = "用户名长度必须在3-12个字符之间")
    @Column(name = "username", unique = true, nullable = false, length = 50)
    lateinit var username: String

    @field:NotBlank(message = "密码不能为空")
    @Column(name = "password", nullable = false, length = 255)
    lateinit var password: String

    @field:Email(message = "邮箱格式不正确")
    @Column(name = "email", unique = true, nullable = true, length = 100, columnDefinition = "VARCHAR(100) NULL DEFAULT NULL")
    var email: String? = null

    @field:NotBlank(message = "手机号不能为空")
    @Column(name = "phone", unique = true, nullable = false, length = 20)
    lateinit var phone: String

    @Column(name = "nickname", length = 50)
    var nickname: String? = null

    @Column(name = "avatar", length = 255)
    var avatar: String? = null

    @Column(name = "gender")
    var gender: Int = 0 // 0-未知，1-男，2-女

    @Column(name = "birthday")
    var birthday: LocalDate? = null

    @Column(name = "show_birthday", columnDefinition = "TINYINT(1) DEFAULT 1")
    var showBirthday: Boolean = true

    @Column(name = "signature", columnDefinition = "TEXT")
    var signature: String? = null

    @Column(name = "background_cover", length = 255)
    var backgroundCover: String? = null

    @Column(name = "location", length = 100)
    var location: String? = null

    @Column(name = "follow_count")
    var followCount: Long = 0

    @Column(name = "follower_count")
    var followerCount: Long = 0

    @Column(name = "video_count")
    var videoCount: Long = 0

    @Column(name = "like_count")
    var likeCount: Long = 0

    @Column(name = "status")
    var status: Int = 1 // 0-已禁用，1-正常，2-待审核，3-已注销

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: LocalDateTime = LocalDateTime.now()

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()

    constructor(
        id: Long = 0,
        username: String,
        password: String,
        email: String? = null,
        phone: String,
        nickname: String? = null,
        avatar: String? = null,
        backgroundCover: String? = null,
        gender: Int = 0,
        birthday: LocalDate? = null,
        showBirthday: Boolean = true,
        signature: String? = null,
        location: String? = null,
        followCount: Long = 0,
        followerCount: Long = 0,
        videoCount: Long = 0,
        likeCount: Long = 0,
        status: Int = 1,
        createdAt: LocalDateTime = LocalDateTime.now(),
        updatedAt: LocalDateTime = LocalDateTime.now()
    ) : this() {
        this.id = id
        this.username = username
        this.password = password
        this.email = email
        this.phone = phone
        this.nickname = nickname
        this.avatar = avatar
        this.backgroundCover = backgroundCover
        this.gender = gender
        this.birthday = birthday
        this.showBirthday = showBirthday
        this.signature = signature
        this.location = location
        this.followCount = followCount
        this.followerCount = followerCount
        this.videoCount = videoCount
        this.likeCount = likeCount
        this.status = status
        this.createdAt = createdAt
        this.updatedAt = updatedAt
    }
    /**
     * 获取用户状态描述
     */
    fun getStatusDescription(): String {
        return when (status) {
            0 -> "已禁用"
            1 -> "正常"
            2 -> "待审核"
            3 -> "已注销"
            else -> "未知"
        }
    }

    /**
     * 获取性别描述
     */
    fun getGenderDescription(): String {
        return when (gender) {
            0 -> "未知"
            1 -> "男"
            2 -> "女"
            else -> "未知"
        }
    }

    /**
     * 检查用户是否激活
     */
    fun isActive(): Boolean {
        return status == 1
    }

    /**
     * 检查用户是否被禁用
     */
    fun isDisabled(): Boolean {
        return status == 0
    }

    /**
     * 检查用户是否已注销
     */
    fun isDeleted(): Boolean {
        return status == 3
    }
}
