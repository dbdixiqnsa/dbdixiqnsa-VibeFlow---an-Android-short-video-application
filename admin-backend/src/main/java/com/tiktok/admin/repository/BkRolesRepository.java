package com.tiktok.admin.repository;

import com.tiktok.admin.entity.BkRoles;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 角色表 Repository
 */
@Repository
public interface BkRolesRepository extends JpaRepository<BkRoles, Long>, JpaSpecificationExecutor<BkRoles> {

    /**
     * 根据角色代码查找角色
     */
    Optional<BkRoles> findByRoleCode(String roleCode);

    /**
     * 根据角色名称查找角色
     */
    Optional<BkRoles> findByRoleName(String roleName);

    /**
     * 查找所有非系统角色（可删除的角色）
     */
    List<BkRoles> findByIsSystemOrderBySortOrderAsc(Integer isSystem);

    /**
     * 查找所有角色按排序顺序
     */
    List<BkRoles> findAllByOrderBySortOrderAsc();

    /**
     * 根据角色代码列表查找角色
     */
    List<BkRoles> findByRoleCodeIn(List<String> roleCodes);

    /**
     * 统计拥有指定角色的用户数量
     */
    @Query("SELECT COUNT(ur) FROM BkUserRoles ur WHERE ur.roleId = :roleId")
    long countUsersByRoleId(@Param("roleId") Long roleId);
}