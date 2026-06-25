package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

/**
 * 审批历史表
 */
@Data
@Entity
@Table(name = "bk_shop_application_status_history")
public class BkShopApplicationStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_id", nullable = false)
    private Long applicationId; // 关联申请ID

    @Column(name = "operator_admin_id")
    private Long operatorAdminId; // 操作管理员ID

    @Column(name = "from_status")
    private String fromStatus; // 变更前状态

    @Column(name = "to_status", nullable = false)
    private String toStatus; // 变更后状态

    @Column(columnDefinition = "TEXT")
    private String reason; // 操作原因

    @Column(columnDefinition = "TEXT")
    private String note; // 备注

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}