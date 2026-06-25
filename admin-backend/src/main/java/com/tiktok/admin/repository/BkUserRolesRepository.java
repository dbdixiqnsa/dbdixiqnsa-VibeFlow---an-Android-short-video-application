package com.tiktok.admin.repository;

import com.tiktok.admin.entity.BkUserRoles;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 用户角色关联表 Repository
 */
@Repository
public interface BkUserRolesRepository extends JpaRepository<BkUserRoles, Long>, JpaSpecificationExecutor<BkUserRoles> {

    /**
     * 根据用户ID查找用户的角色关联
     */
    List<BkUserRoles> findByUserId(Long userId);

    /**
     * 根据角色ID查找拥有该角色的用户关联
     */
    List<BkUserRoles> findByRoleId(Long roleId);

    /**
     * 删除用户的所有角色关联
     */
    @Modifying
    @Query("DELETE FROM BkUserRoles ur WHERE ur.userId = :userId")
    void deleteByUserId(@Param("userId") Long userId);

    /**
     * 删除指定用户的指定角色关联
     */
    @Modifying
    @Query("DELETE FROM BkUserRoles ur WHERE ur.userId = :userId AND ur.roleId = :roleId")
    void deleteByUserIdAndRoleId(@Param("userId") Long userId, @Param("roleId") Long roleId);

    /**
     * 检查用户是否拥有指定角色
     */
    boolean existsByUserIdAndRoleId(Long userId, Long roleId);

    /**
     * 根据用户ID列表查找角色关联
     */
    List<BkUserRoles> findByUserIdIn(List<Long> userIds);

    /**
     * 根据角色ID列表查找用户关联
     */
    List<BkUserRoles> findByRoleIdIn(List<Long> roleIds);
}