package com.tiktok.admin.repository;

import com.tiktok.admin.entity.BkRolePermissions;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 角色权限关联表 Repository
 */
@Repository
public interface BkRolePermissionsRepository extends JpaRepository<BkRolePermissions, Long>, JpaSpecificationExecutor<BkRolePermissions> {

    /**
     * 根据角色ID查找角色的权限关联
     */
    List<BkRolePermissions> findByRoleId(Long roleId);

    /**
     * 根据权限ID查找拥有该权限的角色关联
     */
    List<BkRolePermissions> findByPermissionId(Long permissionId);

    /**
     * 删除角色的所有权限关联
     */
    @Modifying
    @Query("DELETE FROM BkRolePermissions rp WHERE rp.roleId = :roleId")
    void deleteByRoleId(@Param("roleId") Long roleId);

    /**
     * 删除指定角色的指定权限关联
     */
    @Modifying
    @Query("DELETE FROM BkRolePermissions rp WHERE rp.roleId = :roleId AND rp.permissionId = :permissionId")
    void deleteByRoleIdAndPermissionId(@Param("roleId") Long roleId, @Param("permissionId") Long permissionId);

    /**
     * 检查角色是否拥有指定权限
     */
    boolean existsByRoleIdAndPermissionId(Long roleId, Long permissionId);

    /**
     * 根据角色ID列表查找权限关联（包含权限详情）
     */
    @Query("SELECT rp FROM BkRolePermissions rp JOIN FETCH rp.permission WHERE rp.roleId IN :roleIds")
    List<BkRolePermissions> findByRoleIdIn(List<Long> roleIds);

    /**
     * 根据权限ID列表查找角色关联
     */
    List<BkRolePermissions> findByPermissionIdIn(List<Long> permissionIds);

    /**
     * 获取所有角色权限关联（包含权限详情）
     */
    @Query("SELECT rp FROM BkRolePermissions rp JOIN FETCH rp.permission")
    List<BkRolePermissions> findAllWithPermissions();
}