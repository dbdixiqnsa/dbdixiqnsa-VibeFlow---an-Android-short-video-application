package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户基础信息表
 */
@Data
@Entity
@Table(name = "users")
public class Users {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String username;

    @Column(nullable = false)
    private String password;

    @Column(unique = true)
    private String email;

    @Column(unique = true, nullable = false)
    private String phone;

    private String nickname;

    private String avatar;

    @Column(columnDefinition = "TINYINT DEFAULT 0")
    private Integer gender; // 性别：0-不展示，1-男，2-女

    private LocalDate birthday;

    @Column(name = "show_birthday", columnDefinition = "TINYINT DEFAULT 1")
    private Integer showBirthday; // 是否展示生日：0-不展示，1-展示

    @Column(columnDefinition = "TEXT")
    private String signature; // 个人签名/简介

    @Column(name = "background_cover")
    private String backgroundCover; // 背景封面URL地址

    private String location; // 用户所在城市/地区

    @Column(name = "follow_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long followCount; // 关注人数统计

    @Column(name = "follower_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long followerCount; // 粉丝人数统计

    @Column(name = "video_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long videoCount; // 发布视频数量统计

    @Column(name = "like_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long likeCount; // 获得点赞总数统计

    @Column(name = "favorite_count", columnDefinition = "BIGINT DEFAULT 0")
    private Long favoriteCount; // 被收藏总数统计

    @Column(columnDefinition = "TINYINT DEFAULT 1")
    private Integer status; // 账户状态：0-已禁用，1-正常，2-待审核，3-已注销

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}