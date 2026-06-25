package com.tiktok.admin.service;

import com.tiktok.admin.entity.BkAdminUsers;
import com.tiktok.admin.entity.BkUserRoles;
import com.tiktok.admin.entity.dto.AdminUserDTO;
import com.tiktok.admin.repository.BkAdminUsersRepository;
import com.tiktok.admin.repository.BkUserRolesRepository;
import com.tiktok.admin.repository.BkRolesRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 管理员用户服务 - 基于RBAC权限系统
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final BkAdminUsersRepository bkAdminUsersRepository;
    private final BkUserRolesRepository bkUserRolesRepository;
    private final BkRolesRepository bkRolesRepository;
    private final AuthService authService;

    /**
     * 分页查询管理员用户
     */
    public Page<BkAdminUsers> findAdminUsers(Pageable pageable, Integer isActive, Integer isSuperAdmin) {
        Specification<BkAdminUsers> spec = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (isActive != null) {
                predicates.add(criteriaBuilder.equal(root.get("isActive"), isActive));
            }

            if (isSuperAdmin != null) {
                predicates.add(criteriaBuilder.equal(root.get("isSuperAdmin"), isSuperAdmin));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };

        return bkAdminUsersRepository.findAll(spec, pageable);
    }

    /**
     * 分页查询管理员用户DTO（包含角色信息）
     */
    public Page<AdminUserDTO> findAdminUsersWithRoles(Pageable pageable, Integer isActive, Integer isSuperAdmin) {
        Page<BkAdminUsers> users = findAdminUsers(pageable, isActive, isSuperAdmin);
        return users.map(this::convertToDTO);
    }

    /**
     * 根据ID查找管理员用户
     */
    public Optional<BkAdminUsers> findById(Long id) {
        return bkAdminUsersRepository.findById(id);
    }

    /**
     * 根据ID查找管理员用户DTO（包含角色信息）
     */
    public Optional<AdminUserDTO> findDTOById(Long id) {
        Optional<BkAdminUsers> user = findById(id);
        return user.map(this::convertToDTO);
    }

    /**
     * 根据用户名查找管理员用户
     */
    public Optional<BkAdminUsers> findByUsername(String username) {
        return bkAdminUsersRepository.findByUsername(username);
    }

    /**
     * 更新管理员用户信息
     */
    @Transactional
    public void updateAdminUser(Long id, String displayName, String email, String phone, Integer isActive) {
        Optional<BkAdminUsers> adminUserOpt = bkAdminUsersRepository.findById(id);
        if (adminUserOpt.isPresent()) {
            BkAdminUsers adminUser = adminUserOpt.get();

            // 不允许修改超级管理员的激活状态
            if (adminUser.getIsSuperAdmin() == 1 && isActive != null && isActive == 0) {
                throw new RuntimeException("不能禁用超级管理员");
            }

            if (displayName != null) adminUser.setDisplayName(displayName);
            if (email != null) adminUser.setEmail(email);
            if (phone != null) adminUser.setPhone(phone);
            if (isActive != null) adminUser.setIsActive(isActive);

            bkAdminUsersRepository.save(adminUser);
            log.info("更新管理员用户信息: id={}", id);
        } else {
            throw new RuntimeException("管理员用户不存在: " + id);
        }
    }

    /**
     * 为用户分配角色
     */
    @Transactional
    public void assignRolesToUser(Long userId, List<Long> roleIds, Long assignedBy) {
        Optional<BkAdminUsers> userOpt = bkAdminUsersRepository.findById(userId);
        if (userOpt.isEmpty()) {
            throw new RuntimeException("用户不存在");
        }

        BkAdminUsers user = userOpt.get();

        // 超级管理员不能被修改角色
        if (user.getIsSuperAdmin() == 1) {
            throw new RuntimeException("不能修改超级管理员的角色");
        }

        // 删除用户现有的所有角色
        bkUserRolesRepository.deleteByUserId(userId);

        // 为用户分配新角色
        for (Long roleId : roleIds) {
            if (bkRolesRepository.existsById(roleId)) {
                BkUserRoles userRole = new BkUserRoles();
                userRole.setUserId(userId);
                userRole.setRoleId(roleId);
                userRole.setAssignedBy(assignedBy);
                bkUserRolesRepository.save(userRole);
            }
        }

        log.info("为用户分配角色: userId={}, roleIds={}, assignedBy={}", userId, roleIds, assignedBy);
    }

    /**
     * 获取用户的角色ID列表
     */
    public List<Long> getUserRoleIds(Long userId) {
        return bkUserRolesRepository.findByUserId(userId).stream()
                .map(BkUserRoles::getRoleId)
                .collect(Collectors.toList());
    }

    /**
     * 删除管理员用户
     */
    @Transactional
    public void deleteAdminUser(Long id) {
        if (!bkAdminUsersRepository.existsById(id)) {
            throw new RuntimeException("管理员用户不存在: " + id);
        }

        Optional<BkAdminUsers> adminUserOpt = bkAdminUsersRepository.findById(id);
        if (adminUserOpt.isPresent()) {
            BkAdminUsers user = adminUserOpt.get();

            // 不允许删除超级管理员
            if (user.getIsSuperAdmin() == 1) {
                throw new RuntimeException("不能删除超级管理员");
            }

            // 不允许删除admin用户
            if ("admin".equals(user.getUsername())) {
                throw new RuntimeException("不能删除默认管理员用户");
            }
        }

        // 删除用户的角色关联
        bkUserRolesRepository.deleteByUserId(id);

        // 删除用户
        bkAdminUsersRepository.deleteById(id);
        log.info("删除管理员用户: id={}", id);
    }

    /**
     * 获取管理员用户统计信息
     */
    public AdminUserStats getAdminUserStats() {
        long totalAdminUsers = bkAdminUsersRepository.count();
        long activeAdminUsers = bkAdminUsersRepository.countByIsActive(1);
        long superAdminUsers = bkAdminUsersRepository.countByIsSuperAdmin(1);

        return new AdminUserStats(totalAdminUsers, activeAdminUsers, superAdminUsers);
    }

    /**
     * 将BkAdminUsers转换为AdminUserDTO
     */
    private AdminUserDTO convertToDTO(BkAdminUsers user) {
        AdminUserDTO dto = new AdminUserDTO();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setDisplayName(user.getDisplayName());
        dto.setPhone(user.getPhone());
        dto.setAvatar(user.getAvatar());
        dto.setIsActive(user.getIsActive());
        dto.setIsSuperAdmin(user.getIsSuperAdmin());
        dto.setLastLoginAt(user.getLastLoginAt());
        dto.setLastLoginIp(user.getLastLoginIp());
        dto.setLoginCount(user.getLoginCount());
        dto.setCreatedAt(user.getCreatedAt());
        dto.setUpdatedAt(user.getUpdatedAt());

        // 获取用户的角色信息
        List<String> roles = authService.getUserRoles(user.getId());
        List<String> roleNames = bkUserRolesRepository.findByUserId(user.getId()).stream()
                .map(ur -> ur.getRole().getRoleName())
                .collect(Collectors.toList());

        dto.setRoles(roles);
        dto.setRoleNames(roleNames);

        return dto;
    }

    /**
     * 管理员用户统计数据类
     */
    public static class AdminUserStats {
        public final long totalAdminUsers;
        public final long activeAdminUsers;
        public final long superAdminUsers;

        public AdminUserStats(long totalAdminUsers, long activeAdminUsers, long superAdminUsers) {
            this.totalAdminUsers = totalAdminUsers;
            this.activeAdminUsers = activeAdminUsers;
            this.superAdminUsers = superAdminUsers;
        }
    }
}