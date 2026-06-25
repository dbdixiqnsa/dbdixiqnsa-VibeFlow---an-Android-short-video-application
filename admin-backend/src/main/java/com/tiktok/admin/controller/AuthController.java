package com.tiktok.admin.controller;

import com.tiktok.admin.config.JwtTokenUtil;
import com.tiktok.admin.entity.BkAdminUsers;
import com.tiktok.admin.entity.dto.LoginRequest;
import com.tiktok.admin.entity.dto.LoginResponse;
import com.tiktok.admin.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;

import java.util.HashMap;
import java.util.Map;

/**
 * 认证控制器 - 基于RBAC权限系统
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenUtil jwtTokenUtil;
    private final AuthService authService;

    /**
     * 管理员登录
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest loginRequest) {
        try {
            // 使用新的登录逻辑
            LoginResponse loginResponse = authService.login(
                loginRequest.getUsername(),
                loginRequest.getPassword()
            );

            // 生成JWT token
            UserDetails userDetails = authService.loadUserByUsername(loginRequest.getUsername());
            String token = jwtTokenUtil.generateToken(userDetails);

            loginResponse.setToken(token);

            return ResponseEntity.ok(loginResponse);

        } catch (Exception e) {
            log.error("Login failed for user: {}", loginRequest.getUsername(), e);
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * 管理员用户注册
     */
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest registerRequest) {
        try {
            // 验证输入
            if (!registerRequest.getPassword().equals(registerRequest.getConfirmPassword())) {
                return ResponseEntity.badRequest().body(Map.of("error", "两次输入的密码不一致"));
            }

            // 检查用户名是否已存在
            if (authService.isUsernameExists(registerRequest.getUsername())) {
                return ResponseEntity.badRequest().body(Map.of("error", "用户名已存在"));
            }

            // 检查邮箱是否已存在（如果提供）
            if (registerRequest.getEmail() != null && !registerRequest.getEmail().isEmpty()) {
                if (authService.isEmailExists(registerRequest.getEmail())) {
                    return ResponseEntity.badRequest().body(Map.of("error", "邮箱已被使用"));
                }
            }

            // 创建新管理员用户
            BkAdminUsers newUser = authService.registerAdminUser(
                registerRequest.getUsername(),
                registerRequest.getPassword(),
                registerRequest.getDisplayName(),
                registerRequest.getEmail(),
                registerRequest.getPhone()
            );

            Map<String, Object> userMap = new HashMap<>();
            userMap.put("id", newUser.getId());
            userMap.put("username", newUser.getUsername());
            userMap.put("displayName", newUser.getDisplayName());
            userMap.put("email", newUser.getEmail());
            userMap.put("phone", newUser.getPhone());
            userMap.put("isActive", newUser.getIsActive());
            userMap.put("isSuperAdmin", newUser.getIsSuperAdmin());

            Map<String, Object> response = new HashMap<>();
            response.put("message", "注册成功");
            response.put("user", userMap);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("Registration failed for user: {}", registerRequest.getUsername(), e);
            return ResponseEntity.badRequest().body(Map.of("error", "注册失败: " + e.getMessage()));
        }
    }

    /**
     * 获取当前用户信息
     */
    @GetMapping("/me")
    public ResponseEntity<?> getCurrentUser(HttpServletRequest request) {
        try {
            // 首先尝试从SecurityContext获取认证信息
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

            // 检查认证是否有效
            if (authentication == null || !authentication.isAuthenticated() ||
                authentication.getPrincipal().equals("anonymousUser")) {
                return ResponseEntity.status(401).body(Map.of("error", "用户未认证"));
            }

            String username = authentication.getName();

            BkAdminUsers adminUser = authService.getAdminUser(username);
            if (adminUser == null) {
                return ResponseEntity.notFound().build();
            }

            // 构建完整的用户信息响应
            Map<String, Object> userInfo = new HashMap<>();
            userInfo.put("id", adminUser.getId());
            userInfo.put("username", adminUser.getUsername());
            userInfo.put("displayName", adminUser.getDisplayName());
            userInfo.put("email", adminUser.getEmail());
            userInfo.put("phone", adminUser.getPhone());
            userInfo.put("avatar", adminUser.getAvatar());
            userInfo.put("isActive", adminUser.getIsActive());
            userInfo.put("isSuperAdmin", adminUser.getIsSuperAdmin());
            userInfo.put("lastLoginAt", adminUser.getLastLoginAt());
            userInfo.put("lastLoginIp", adminUser.getLastLoginIp());
            userInfo.put("loginCount", adminUser.getLoginCount());
            userInfo.put("createdAt", adminUser.getCreatedAt());
            userInfo.put("updatedAt", adminUser.getUpdatedAt());

            // 获取用户的角色和权限信息
            userInfo.put("roles", authService.getUserRoles(adminUser.getId()));
            userInfo.put("permissions", authService.getUserPermissions(adminUser.getId()));

            return ResponseEntity.ok(userInfo);

        } catch (Exception e) {
            log.error("Failed to get current user info", e);
            return ResponseEntity.status(500).body(Map.of("error", "获取用户信息失败"));
        }
    }

    /**
     * 刷新Token
     */
    @PostMapping("/refresh-token")
    public ResponseEntity<?> refreshToken() {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String username = authentication.getName();

            UserDetails userDetails = authService.loadUserByUsername(username);
            String newToken = jwtTokenUtil.generateToken(userDetails);

            return ResponseEntity.ok(Map.of("token", newToken));

        } catch (Exception e) {
            log.error("Failed to refresh token", e);
            return ResponseEntity.badRequest().body(Map.of("error", "刷新Token失败"));
        }
    }

    /**
     * 注册请求DTO
     */
    public static class RegisterRequest {
        private String username;
        private String password;
        private String confirmPassword;
        private String displayName;
        private String email;
        private String phone;

        // Getters and Setters
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }

        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }

        public String getConfirmPassword() { return confirmPassword; }
        public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }

        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }

        public String getPhone() { return phone; }
        public void setPhone(String phone) { this.phone = phone; }
    }
}