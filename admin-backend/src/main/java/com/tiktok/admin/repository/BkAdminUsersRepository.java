package com.tiktok.admin.repository;

import com.tiktok.admin.entity.BkAdminUsers;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 后台管理员用户表 Repository
 */
@Repository
public interface BkAdminUsersRepository extends JpaRepository<BkAdminUsers, Long>, JpaSpecificationExecutor<BkAdminUsers> {

    /**
     * 根据用户名查找管理员
     */
    Optional<BkAdminUsers> findByUsername(String username);

    /**
     * 根据邮箱查找管理员
     */
    Optional<BkAdminUsers> findByEmail(String email);

    /**
     * 根据用户名或邮箱查找管理员（用于登录）
     */
    @Query("SELECT u FROM BkAdminUsers u WHERE (u.username = :usernameOrEmail OR u.email = :usernameOrEmail) AND u.isActive = 1")
    Optional<BkAdminUsers> findByUsernameOrEmailAndActive(@Param("usernameOrEmail") String usernameOrEmail);

    /**
     * 查找所有激活的管理员
     */
    List<BkAdminUsers> findByIsActiveOrderByCreatedAtDesc(Integer isActive);

    /**
     * 查找所有超级管理员
     */
    List<BkAdminUsers> findByIsSuperAdmin(Integer isSuperAdmin);

    /**
     * 统计激活状态的管理员用户数
     */
    long countByIsActive(Integer isActive);

    /**
     * 统计超级管理员数量
     */
    long countByIsSuperAdmin(Integer isSuperAdmin);
}