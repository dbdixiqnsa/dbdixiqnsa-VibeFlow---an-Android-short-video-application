package com.tiktok.admin.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 申请材料表
 */
@Data
@Entity
@Table(name = "shop_application_documents")
public class ShopApplicationDocuments {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_id", nullable = false)
    private Long applicationId; // 关联申请ID

    @Column(name = "doc_type")
    private String docType; // 材料类型

    @Column(nullable = false)
    private String url; // 文件URL

    @Column
    private String filename; // 文件名

    @Column(name = "uploaded_by")
    private Long uploadedBy; // 上传者ID

    @Column(name = "uploaded_at")
    private LocalDateTime uploadedAt; // 上传时间

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}