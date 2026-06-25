package com.tiktok.admin.entity.dto;

import lombok.Data;

/**
 * 登录请求DTO
 */
@Data
public class LoginRequest {
    private String username; // 用户名或邮箱
    private String password; // 密码
}