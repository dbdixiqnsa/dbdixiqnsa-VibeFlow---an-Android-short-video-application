package com.tiktok.admin.entity.dto;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理员用户信息DTO
 */
@Data
public class AdminUserDTO {
    private Long id;
    private String username;
    private String email;
    private String displayName;
    private String phone;
    private String avatar;
    private Integer isActive;
    private Integer isSuperAdmin;
    private LocalDateTime lastLoginAt;
    private String lastLoginIp;
    private Long loginCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 关联信息
    private List<String> roles; // 用户拥有的角色代码
    private List<String> roleNames; // 用户拥有的角色名称
}