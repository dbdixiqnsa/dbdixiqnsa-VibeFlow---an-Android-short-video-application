package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import java.time.LocalDateTime;

/**
 * 店铺表
 */
@Data
@Entity
@Table(name = "stores")
@EntityListeners(AuditingEntityListener.class)
public class Stores {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_id")
    private Long applicationId; // 关联 shop_applications.id

    @Column(name = "user_id", nullable = false)
    private Long userId; // 关联 users.id

    @Column(nullable = false)
    private String name; // 店铺名称

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "ENUM('ACTIVE','SUSPENDED','CLOSED') DEFAULT 'ACTIVE'")
    private Status status = Status.ACTIVE; // 店铺状态

    @Column(name = "logo_url")
    private String logoUrl; // 店铺头像URL

    @Column(name = "banner_url")
    private String bannerUrl; // 店铺横幅URL

    @Column(name = "license_url")
    private String licenseUrl; // 营业执照URL

    @Column(name = "contact_phone")
    private String contactPhone; // 联系电话

    @Column(name = "contact_email")
    private String contactEmail; // 联系邮箱

    @Column
    private String address; // 店铺地址

    @Column
    private String description; // 店铺描述

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * 店铺状态枚举
     */
    public enum Status {
        ACTIVE("正常营业"),
        SUSPENDED("暂停营业"),
        CLOSED("已关闭");

        private final String description;

        Status(String description) {
            this.description = description;
        }

        public String getDescription() {
            return description;
        }
    }
}