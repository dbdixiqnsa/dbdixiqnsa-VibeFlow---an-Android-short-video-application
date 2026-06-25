package com.tiktok.admin.repository;

import com.tiktok.admin.entity.BkPermissions;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 权限表 Repository
 */
@Repository
public interface BkPermissionsRepository extends JpaRepository<BkPermissions, Long>, JpaSpecificationExecutor<BkPermissions> {

    /**
     * 根据权限代码查找权限
     */
    Optional<BkPermissions> findByPermissionCode(String permissionCode);

    /**
     * 根据权限名称查找权限
     */
    List<BkPermissions> findByPermissionNameContaining(String permissionName);

    /**
     * 根据模块查找权限
     */
    List<BkPermissions> findByModuleOrderByPermissionCodeAsc(String module);

    /**
     * 查找所有模块
     */
    @Query("SELECT DISTINCT p.module FROM BkPermissions p WHERE p.module IS NOT NULL ORDER BY p.module")
    List<String> findAllModules();

    /**
     * 根据权限代码列表查找权限
     */
    List<BkPermissions> findByPermissionCodeIn(List<String> permissionCodes);

    /**
     * 统计拥有指定权限的角色数量
     */
    @Query("SELECT COUNT(rp) FROM BkRolePermissions rp WHERE rp.permissionId = :permissionId")
    long countRolesByPermissionId(@Param("permissionId") Long permissionId);
}