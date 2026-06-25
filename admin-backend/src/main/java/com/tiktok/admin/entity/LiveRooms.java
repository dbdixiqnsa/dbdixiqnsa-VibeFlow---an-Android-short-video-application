package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 直播间表
 */
@Data
@Entity
@Table(name = "live_rooms")
public class LiveRooms {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "title")
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "cover")
    private String cover;

    @Column(name = "stream_key", nullable = false)
    private String streamKey;

    @Column(name = "status")
    private Integer status;

    @Column(name = "viewer_count")
    private Integer viewerCount;

    @Column(name = "like_count")
    private Long likeCount;

    @Column(name = "start_time")
    private LocalDateTime startTime;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}