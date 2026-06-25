package com.tiktok.admin.service;

import com.tiktok.admin.entity.BkRoles;
import com.tiktok.admin.entity.BkRolePermissions;
import com.tiktok.admin.entity.dto.RoleDTO;
import com.tiktok.admin.repository.BkRolesRepository;
import com.tiktok.admin.repository.BkRolePermissionsRepository;
import com.tiktok.admin.repository.BkPermissionsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 角色管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoleService {

    private final BkRolesRepository bkRolesRepository;
    private final BkPermissionsRepository bkPermissionsRepository;
    private final BkRolePermissionsRepository bkRolePermissionsRepository;

    /**
     * 获取所有角色
     */
    public List<BkRoles> getAllRoles() {
        return bkRolesRepository.findAllByOrderBySortOrderAsc();
    }

    /**
     * 分页获取角色
     */
    public Page<BkRoles> getRoles(Pageable pageable) {
        return bkRolesRepository.findAll(pageable);
    }

    /**
     * 分页获取角色DTO（包含权限信息）
     */
    public Page<RoleDTO> getRolesWithPermissions(Pageable pageable) {
        Page<BkRoles> roles = getRoles(pageable);
        return roles.map(this::convertToDTO);
    }

    /**
     * 根据ID获取角色
     */
    public Optional<BkRoles> getRoleById(Long id) {
        return bkRolesRepository.findById(id);
    }

    /**
     * 根据ID获取角色DTO
     */
    public Optional<RoleDTO> getRoleDTOById(Long id) {
        Optional<BkRoles> role = getRoleById(id);
        return role.map(this::convertToDTO);
    }

    /**
     * 根据角色代码获取角色
     */
    public Optional<BkRoles> getRoleByCode(String roleCode) {
        return bkRolesRepository.findByRoleCode(roleCode);
    }

    /**
     * 创建角色
     */
    @Transactional
    public BkRoles createRole(String roleCode, String roleName, String description, Integer sortOrder) {
        // 检查角色代码是否已存在
        if (bkRolesRepository.findByRoleCode(roleCode).isPresent()) {
            throw new RuntimeException("角色代码已存在: " + roleCode);
        }

        BkRoles role = new BkRoles();
        role.setRoleCode(roleCode);
        role.setRoleName(roleName);
        role.setDescription(description);
        role.setIsSystem(0); // 新创建的角色不是系统角色
        role.setSortOrder(sortOrder != null ? sortOrder : 0);

        BkRoles savedRole = bkRolesRepository.save(role);
        log.info("创建角色: {}", roleCode);
        return savedRole;
    }

    /**
     * 更新角色
     */
    @Transactional
    public BkRoles updateRole(Long id, String roleName, String description, Integer sortOrder) {
        Optional<BkRoles> roleOpt = bkRolesRepository.findById(id);
        if (roleOpt.isEmpty()) {
            throw new RuntimeException("角色不存在: " + id);
        }

        BkRoles role = roleOpt.get();

        // 系统角色只能修改描述和排序
        if (role.getIsSystem() == 1) {
            if (roleName != null && !roleName.equals(role.getRoleName())) {
                throw new RuntimeException("不能修改系统角色的名称");
            }
        } else {
            if (roleName != null) role.setRoleName(roleName);
        }

        if (description != null) role.setDescription(description);
        if (sortOrder != null) role.setSortOrder(sortOrder);

        BkRoles savedRole = bkRolesRepository.save(role);
        log.info("更新角色: id={}", id);
        return savedRole;
    }

    /**
     * 删除角色
     */
    @Transactional
    public void deleteRole(Long id) {
        Optional<BkRoles> roleOpt = bkRolesRepository.findById(id);
        if (roleOpt.isEmpty()) {
            throw new RuntimeException("角色不存在: " + id);
        }

        BkRoles role = roleOpt.get();

        // 系统角色不能删除
        if (role.getIsSystem() == 1) {
            throw new RuntimeException("不能删除系统角色");
        }

        // 删除角色的权限关联
        bkRolePermissionsRepository.deleteByRoleId(id);

        // 删除角色
        bkRolesRepository.deleteById(id);
        log.info("删除角色: id={}", id);
    }

    /**
     * 为角色分配权限
     */
    @Transactional
    public void assignPermissionsToRole(Long roleId, List<Long> permissionIds) {
        Optional<BkRoles> roleOpt = bkRolesRepository.findById(roleId);
        if (roleOpt.isEmpty()) {
            throw new RuntimeException("角色不存在");
        }

        BkRoles role = roleOpt.get();

        // 系统角色的权限不能修改
        if (role.getIsSystem() == 1) {
            throw new RuntimeException("不能修改系统角色的权限");
        }

        // 删除角色现有的所有权限
        bkRolePermissionsRepository.deleteByRoleId(roleId);

        // 为角色分配新权限
        for (Long permissionId : permissionIds) {
            if (bkPermissionsRepository.existsById(permissionId)) {
                BkRolePermissions rolePermission = new BkRolePermissions();
                rolePermission.setRoleId(roleId);
                rolePermission.setPermissionId(permissionId);
                bkRolePermissionsRepository.save(rolePermission);
            }
        }

        log.info("为角色分配权限: roleId={}, permissionIds={}", roleId, permissionIds);
    }

    /**
     * 获取角色的权限ID列表
     */
    public List<Long> getRolePermissionIds(Long roleId) {
        return bkRolePermissionsRepository.findByRoleId(roleId).stream()
                .map(BkRolePermissions::getPermissionId)
                .collect(Collectors.toList());
    }

    /**
     * 将BkRoles转换为RoleDTO
     */
    private RoleDTO convertToDTO(BkRoles role) {
        RoleDTO dto = new RoleDTO();
        dto.setId(role.getId());
        dto.setRoleCode(role.getRoleCode());
        dto.setRoleName(role.getRoleName());
        dto.setDescription(role.getDescription());
        dto.setIsSystem(role.getIsSystem());
        dto.setSortOrder(role.getSortOrder());
        dto.setCreatedAt(role.getCreatedAt());
        dto.setUpdatedAt(role.getUpdatedAt());

        // 获取角色的权限信息
        List<String> permissions = bkRolePermissionsRepository.findByRoleId(role.getId()).stream()
                .map(rp -> rp.getPermission().getPermissionCode())
                .collect(Collectors.toList());

        List<String> permissionNames = bkRolePermissionsRepository.findByRoleId(role.getId()).stream()
                .map(rp -> rp.getPermission().getPermissionName())
                .collect(Collectors.toList());

        dto.setPermissions(permissions);
        dto.setPermissionNames(permissionNames);

        // 获取拥有此角色的用户数量
        dto.setUserCount((int) bkRolesRepository.countUsersByRoleId(role.getId()));

        return dto;
    }
}