package com.tiktok.admin.entity.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 权限DTO
 */
@Data
public class PermissionDTO {
    private Long id;
    private String permissionCode;
    private String permissionName;
    private String description;
    private String module;
    private String resource;
    private String action;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 统计信息
    private Integer roleCount; // 拥有此权限的角色数量
}