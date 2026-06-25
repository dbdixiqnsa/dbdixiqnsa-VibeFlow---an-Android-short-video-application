package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 开店申请主表
 */
@Data
@Entity
@Table(name = "shop_applications")
public class ShopApplications {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId; // 提交申请的用户ID，关联 users(id)

    @Column(name = "merchant_type", nullable = false)
    private String merchantType; // 商家类型

    @Column(name = "store_name")
    private String storeName; // 店铺名称/公司名

    @Column(name = "contact_name")
    private String contactName; // 联系人/法定代表人姓名

    @Column(name = "contact_phone")
    private String contactPhone; // 联系人电话

    @Column(name = "contact_email")
    private String contactEmail; // 联系人邮箱

    @Column(name = "business_license_no")
    private String businessLicenseNo; // 营业执照编号

    @Column(name = "legal_person_id")
    private String legalPersonId; // 法定代表人身份证号

    @Column(nullable = false)
    private String status; // 申请状态

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason; // 被拒绝时的原因

    @Column(name = "assigned_reviewer_id")
    private Long assignedReviewerId; // 分配的审核员ID（指向 bk_admin_users.id）

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}