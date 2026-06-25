package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Users;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 用户基础信息表 Repository
 */
@Repository
public interface UsersRepository extends JpaRepository<Users, Long>, JpaSpecificationExecutor<Users> {

    /**
     * 根据用户名查找用户
     */
    Optional<Users> findByUsername(String username);

    /**
     * 根据邮箱查找用户
     */
    Optional<Users> findByEmail(String email);

    /**
     * 根据手机号查找用户
     */
    Optional<Users> findByPhone(String phone);

    /**
     * 根据用户名或昵称搜索用户（限20条）
     */
    List<Users> findTop20ByUsernameContainingOrNicknameContaining(String username, String nickname);

    /**
     * 统计指定时间范围内的用户注册数
     */
    long countByCreatedAtBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 统计指定时间之后的用户数
     */
    long countByCreatedAtAfter(LocalDateTime startTime);

    /**
     * 按性别分组统计用户数
     */
    @Query("SELECT u.gender, COUNT(u) FROM Users u GROUP BY u.gender")
    List<Object[]> countByGender();
}