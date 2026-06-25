package com.tiktok.admin.service;

import com.tiktok.admin.entity.BkPermissions;
import com.tiktok.admin.entity.dto.PermissionDTO;
import com.tiktok.admin.repository.BkPermissionsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 权限管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionService {

    private final BkPermissionsRepository bkPermissionsRepository;

    /**
     * 获取所有权限
     */
    public List<BkPermissions> getAllPermissions() {
        return bkPermissionsRepository.findAll();
    }

    /**
     * 分页获取权限
     */
    public Page<BkPermissions> getPermissions(Pageable pageable) {
        return bkPermissionsRepository.findAll(pageable);
    }

    /**
     * 分页获取权限DTO（包含统计信息）
     */
    public Page<PermissionDTO> getPermissionsWithStats(Pageable pageable) {
        Page<BkPermissions> permissions = getPermissions(pageable);
        return permissions.map(this::convertToDTO);
    }

    /**
     * 根据模块获取权限
     */
    public List<BkPermissions> getPermissionsByModule(String module) {
        return bkPermissionsRepository.findByModuleOrderByPermissionCodeAsc(module);
    }

    /**
     * 获取所有模块
     */
    public List<String> getAllModules() {
        return bkPermissionsRepository.findAllModules();
    }

    /**
     * 根据ID获取权限
     */
    public Optional<BkPermissions> getPermissionById(Long id) {
        return bkPermissionsRepository.findById(id);
    }

    /**
     * 根据权限代码获取权限
     */
    public Optional<BkPermissions> getPermissionByCode(String permissionCode) {
        return bkPermissionsRepository.findByPermissionCode(permissionCode);
    }

    /**
     * 创建权限
     */
    @Transactional
    public BkPermissions createPermission(String permissionCode, String permissionName,
                                        String description, String module, String resource, String action) {
        // 检查权限代码是否已存在
        if (bkPermissionsRepository.findByPermissionCode(permissionCode).isPresent()) {
            throw new RuntimeException("权限代码已存在: " + permissionCode);
        }

        BkPermissions permission = new BkPermissions();
        permission.setPermissionCode(permissionCode);
        permission.setPermissionName(permissionName);
        permission.setDescription(description);
        permission.setModule(module);
        permission.setResource(resource);
        permission.setAction(action);

        BkPermissions savedPermission = bkPermissionsRepository.save(permission);
        log.info("创建权限: {}", permissionCode);
        return savedPermission;
    }

    /**
     * 更新权限
     */
    @Transactional
    public BkPermissions updatePermission(Long id, String permissionName, String description,
                                        String module, String resource, String action) {
        Optional<BkPermissions> permissionOpt = bkPermissionsRepository.findById(id);
        if (permissionOpt.isEmpty()) {
            throw new RuntimeException("权限不存在: " + id);
        }

        BkPermissions permission = permissionOpt.get();
        if (permissionName != null) permission.setPermissionName(permissionName);
        if (description != null) permission.setDescription(description);
        if (module != null) permission.setModule(module);
        if (resource != null) permission.setResource(resource);
        if (action != null) permission.setAction(action);

        BkPermissions savedPermission = bkPermissionsRepository.save(permission);
        log.info("更新权限: id={}", id);
        return savedPermission;
    }

    /**
     * 删除权限
     */
    @Transactional
    public void deletePermission(Long id) {
        Optional<BkPermissions> permissionOpt = bkPermissionsRepository.findById(id);
        if (permissionOpt.isEmpty()) {
            throw new RuntimeException("权限不存在: " + id);
        }

        BkPermissions permission = permissionOpt.get();

        // 检查是否有角色在使用此权限
        long roleCount = bkPermissionsRepository.countRolesByPermissionId(id);
        if (roleCount > 0) {
            throw new RuntimeException("权限正在被使用，不能删除");
        }

        bkPermissionsRepository.deleteById(id);
        log.info("删除权限: id={}", id);
    }

    /**
     * 将BkPermissions转换为PermissionDTO
     */
    private PermissionDTO convertToDTO(BkPermissions permission) {
        PermissionDTO dto = new PermissionDTO();
        dto.setId(permission.getId());
        dto.setPermissionCode(permission.getPermissionCode());
        dto.setPermissionName(permission.getPermissionName());
        dto.setDescription(permission.getDescription());
        dto.setModule(permission.getModule());
        dto.setResource(permission.getResource());
        dto.setAction(permission.getAction());
        dto.setCreatedAt(permission.getCreatedAt());
        dto.setUpdatedAt(permission.getUpdatedAt());

        // 获取拥有此权限的角色数量
        dto.setRoleCount((int) bkPermissionsRepository.countRolesByPermissionId(permission.getId()));

        return dto;
    }
}