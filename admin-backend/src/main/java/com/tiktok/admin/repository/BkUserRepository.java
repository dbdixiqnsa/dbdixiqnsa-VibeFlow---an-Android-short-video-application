package com.tiktok.admin.repository;

import com.tiktok.admin.entity.BkUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 后台用户表 Repository
 */
@Repository
public interface BkUserRepository extends JpaRepository<BkUser, Long>, JpaSpecificationExecutor<BkUser> {

    /**
     * 根据用户ID查找后台用户
     */
    Optional<BkUser> findByUserId(Long userId);

    /**
     * 根据用户名查找后台用户
     */
    Optional<BkUser> findByUsername(String username);

    /**
     * 根据用户名查找用户ID
     */
    @Query("SELECT b.userId FROM BkUser b WHERE b.username = :username")
    Optional<Long> findUserIdByUsername(@Param("username") String username);

    /**
     * 统计指定角色的用户数量
     */
    long countByRole(String role);

    /**
     * 统计认证用户数量
     */
    long countByIsVerified(Integer isVerified);

    /**
     * 统计指定状态的用户数量
     */
    long countByStatus(Integer status);
}