package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 视频标签表
 */
@Data
@Entity
@Table(name = "video_tags")
public class VideoTag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tag_name", nullable = false, unique = true, length = 50)
    private String tagName;

    @Column(name = "tag_category", length = 50)
    private String tagCategory;

    @Column(name = "usage_count")
    private Integer usageCount = 0;

    @Column(name = "hot_level")
    private Integer hotLevel = 0;

    @Column(name = "is_system")
    private Integer isSystem = 1;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (usageCount == null) {
            usageCount = 0;
        }
        if (hotLevel == null) {
            hotLevel = 0;
        }
        if (isSystem == null) {
            isSystem = 1;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
