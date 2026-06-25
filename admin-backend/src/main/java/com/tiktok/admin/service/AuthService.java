package com.tiktok.admin.service;

import com.tiktok.admin.entity.BkAdminUsers;
import com.tiktok.admin.entity.dto.LoginResponse;
import com.tiktok.admin.repository.BkAdminUsersRepository;
import com.tiktok.admin.repository.BkUserRolesRepository;
import com.tiktok.admin.repository.BkRolesRepository;
import com.tiktok.admin.repository.BkRolePermissionsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 认证服务 - 基于RBAC权限系统
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService implements UserDetailsService {

    private final BkAdminUsersRepository bkAdminUsersRepository;
    private final BkUserRolesRepository bkUserRolesRepository;
    private final BkRolesRepository bkRolesRepository;
    private final BkRolePermissionsRepository bkRolePermissionsRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // 根据用户名或邮箱查找用户
        BkAdminUsers adminUser = bkAdminUsersRepository.findByUsernameOrEmailAndActive(username).orElse(null);

        if (adminUser == null) {
            throw new UsernameNotFoundException("User not found: " + username);
        }

        // 获取用户的权限列表
        List<String> permissions = getUserPermissions(adminUser.getId());

        // 转换为Spring Security的权限格式
        List<SimpleGrantedAuthority> authorities = permissions.stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
        
        // 如果是超级管理员，确保赋予 ROLE_ADMIN（用于 @PreAuthorize("hasRole('ADMIN')") 检查）
        if (adminUser.getIsSuperAdmin() != null && adminUser.getIsSuperAdmin() == 1) {
            authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
            authorities.add(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
        }

        return User.builder()
                .username(adminUser.getUsername())
                .password(adminUser.getPassword())
                .authorities(authorities)
                .accountExpired(false)
                .accountLocked(adminUser.getIsActive() != 1)
                .credentialsExpired(false)
                .disabled(adminUser.getIsActive() != 1)
                .build();
    }

    /**
     * 获取用户的权限列表
     */
    @Transactional
    public List<String> getUserPermissions(Long userId) {
        // 获取用户的所有角色ID
        List<Long> roleIds = bkUserRolesRepository.findByUserId(userId).stream()
                .map(bkUserRole -> bkUserRole.getRoleId())
                .collect(Collectors.toList());

        // 如果用户是超级管理员，返回所有权限
        BkAdminUsers user = bkAdminUsersRepository.findById(userId).orElse(null);
        if (user != null && user.getIsSuperAdmin() == 1) {
            return bkRolePermissionsRepository.findAllWithPermissions().stream()
                    .map(rp -> rp.getPermission().getPermissionCode())
                    .distinct()
                    .collect(Collectors.toList());
        }

        // 获取角色的所有权限
        return bkRolePermissionsRepository.findByRoleIdIn(roleIds).stream()
                .map(rp -> rp.getPermission().getPermissionCode())
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * 获取用户的角色列表
     */
    public List<String> getUserRoles(Long userId) {
        return bkUserRolesRepository.findByUserId(userId).stream()
                .map(bkUserRole -> bkUserRole.getRole().getRoleCode())
                .collect(Collectors.toList());
    }

    /**
     * 用户登录
     */
    @Transactional
    public LoginResponse login(String usernameOrEmail, String password) {
        BkAdminUsers user = bkAdminUsersRepository.findByUsernameOrEmailAndActive(usernameOrEmail).orElse(null);

        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new RuntimeException("用户名或密码错误");
        }

        // 更新登录信息
        user.setLastLoginAt(LocalDateTime.now());
        user.setLoginCount((user.getLoginCount() != null ? user.getLoginCount() : 0) + 1);
        bkAdminUsersRepository.save(user);

        // 构建登录响应
        LoginResponse response = new LoginResponse();
        response.setId(user.getId());
        response.setUsername(user.getUsername());
        response.setDisplayName(user.getDisplayName());
        response.setEmail(user.getEmail());
        response.setAvatar(user.getAvatar());
        response.setIsSuperAdmin(user.getIsSuperAdmin());
        response.setRoles(getUserRoles(user.getId()));
        response.setPermissions(getUserPermissions(user.getId()));

        return response;
    }

    /**
     * 注册新管理员用户
     */
    @Transactional
    public BkAdminUsers registerAdminUser(String username, String password, String displayName, String email, String phone) {
        // 检查用户名是否已存在
        if (bkAdminUsersRepository.findByUsername(username).isPresent()) {
            throw new RuntimeException("用户名已存在");
        }

        // 检查邮箱是否已存在
        if (email != null && !email.isEmpty() && bkAdminUsersRepository.findByEmail(email).isPresent()) {
            throw new RuntimeException("邮箱已存在");
        }

        // 创建新用户
        BkAdminUsers adminUser = new BkAdminUsers();
        adminUser.setUsername(username);
        adminUser.setPassword(passwordEncoder.encode(password));
        adminUser.setDisplayName(displayName != null ? displayName : username);
        adminUser.setEmail(email != null && !email.isEmpty() ? email : null);
        adminUser.setPhone(phone);
        adminUser.setIsActive(1); // 默认激活
        adminUser.setIsSuperAdmin(0); // 默认不是超级管理员

        return bkAdminUsersRepository.save(adminUser);
    }

    /**
     * 创建默认超级管理员用户（如果不存在）
     */
    @Transactional
    public void createDefaultAdminUser() {
        // 检查是否已存在admin用户
        if (bkAdminUsersRepository.findByUsername("admin").isPresent()) {
            return;
        }

        // 创建默认超级管理员
        BkAdminUsers adminUser = new BkAdminUsers();
        adminUser.setUsername("admin");
        adminUser.setPassword(passwordEncoder.encode("admin123"));
        adminUser.setDisplayName("超级管理员");
        adminUser.setEmail("admin@tiktok.com");
        adminUser.setIsActive(1);
        adminUser.setIsSuperAdmin(1); // 设置为超级管理员

        bkAdminUsersRepository.save(adminUser);

        log.info("默认超级管理员用户已创建，用户名：admin，密码：admin123");
    }

    /**
     * 检查用户名是否存在
     */
    public boolean isUsernameExists(String username) {
        return bkAdminUsersRepository.findByUsername(username).isPresent();
    }

    /**
     * 检查邮箱是否存在
     */
    public boolean isEmailExists(String email) {
        return bkAdminUsersRepository.findByEmail(email).isPresent();
    }

    /**
     * 获取管理员用户信息
     */
    public BkAdminUsers getAdminUser(String username) {
        return bkAdminUsersRepository.findByUsername(username).orElse(null);
    }

    /**
     * 根据ID获取管理员用户
     */
    public BkAdminUsers getAdminUserById(Long userId) {
        return bkAdminUsersRepository.findById(userId).orElse(null);
    }
}