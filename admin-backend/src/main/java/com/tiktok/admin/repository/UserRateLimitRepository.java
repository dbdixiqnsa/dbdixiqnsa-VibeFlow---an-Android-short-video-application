package com.tiktok.admin.repository;

import com.tiktok.admin.entity.UserRateLimit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRateLimitRepository extends JpaRepository<UserRateLimit, Long> {
    
    // 根据用户ID查询限流配置
    Optional<UserRateLimit> findByUserId(Long userId);
    
    // 查询所有有限流配置的用户ID和限流等级
    @Query("SELECT u.userId, u.rateLimitLevel, u.isActive, u.reason FROM UserRateLimit u")
    List<Object[]> findAllRateLimitUserIds();
    
    // 查询所有生效中的限流配置
    List<UserRateLimit> findByIsActive(Integer isActive);
    
    // 分页查询限流配置
    Page<UserRateLimit> findByIsActive(Integer isActive, Pageable pageable);
    
    // 根据限流等级查询
    List<UserRateLimit> findByRateLimitLevel(Double rateLimitLevel);
    
    // 统计限流用户数量
    long countByIsActive(Integer isActive);
    
// 更新限流状态
    @Modifying(clearAutomatically = true)
    @Transactional
    @Query("UPDATE UserRateLimit u SET u.rateLimitLevel = :level, u.reason = :reason, u.operatorId = :operatorId, u.endedAt = :endedAt WHERE u.userId = :userId")
    int updateRateLimit(@Param("userId") Long userId, @Param("level") Double level,
                        @Param("reason") String reason, @Param("operatorId") Long operatorId,
                        @Param("endedAt") java.time.LocalDateTime endedAt);

    // 禁用限流
    @Modifying(clearAutomatically = true)
    @Transactional
    @Query("UPDATE UserRateLimit u SET u.isActive = 0 WHERE u.userId = :userId")
    int disableRateLimit(@Param("userId") Long userId);
}
