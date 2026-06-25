package com.tiktok.merchant.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "stores")
public class Stores {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_id")
    private Long applicationId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, columnDefinition = "ENUM('ACTIVE','SUSPENDED','CLOSED') DEFAULT 'ACTIVE'")
    private String status = "ACTIVE";

    // 新增字段：店铺头像URL
    @Column(name = "logo_url")
    private String logoUrl;

    // 新增字段：店铺横幅URL
    @Column(name = "banner_url")
    private String bannerUrl;

    // 新增字段：营业执照URL
    @Column(name = "license_url")
    private String licenseUrl;

    // 新增字段：联系电话
    @Column(name = "contact_phone")
    private String contactPhone;

    // 新增字段：联系邮箱
    @Column(name = "contact_email")
    private String contactEmail;

    // 新增字段：店铺地址
    @Column
    private String address;

    // 新增字段：店铺描述
    @Column(length = 500)
    private String description;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}