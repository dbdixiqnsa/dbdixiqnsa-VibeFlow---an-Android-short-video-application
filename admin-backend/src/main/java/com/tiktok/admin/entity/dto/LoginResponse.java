package com.tiktok.admin.entity.dto;

import lombok.Data;
import java.util.List;

/**
 * 登录响应DTO
 */
@Data
public class LoginResponse {
    private Long id;
    private String username;
    private String displayName;
    private String email;
    private String avatar;
    private Integer isSuperAdmin;
    private List<String> roles; // 角色代码列表
    private List<String> permissions; // 权限代码列表
    private String token;
}