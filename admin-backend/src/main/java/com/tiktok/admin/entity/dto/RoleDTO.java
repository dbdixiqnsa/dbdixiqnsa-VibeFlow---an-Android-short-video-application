package com.tiktok.admin.entity.dto;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 角色DTO
 */
@Data
public class RoleDTO {
    private Long id;
    private String roleCode;
    private String roleName;
    private String description;
    private Integer isSystem;
    private Integer sortOrder;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 关联信息
    private List<String> permissions; // 角色拥有的权限代码
    private List<String> permissionNames; // 角色拥有的权限名称
    private Integer userCount; // 拥有此角色的用户数量
}