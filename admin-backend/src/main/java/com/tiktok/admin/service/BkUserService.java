package com.tiktok.admin.service;

import com.tiktok.admin.entity.BkUser;
import com.tiktok.admin.repository.BkUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 后台用户服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BkUserService {

    private final BkUserRepository bkUserRepository;
    private final JdbcTemplate jdbcTemplate;

    /**
     * 创建后台用户记录
     */
    @Transactional
    public BkUser createBkUser(Long userId, String username, String nickname, String avatar) {
        BkUser bkUser = new BkUser();
        bkUser.setUserId(userId);
        bkUser.setUsername(username);
        bkUser.setNickname(nickname);
        bkUser.setAvatar(avatar);
        bkUser.setRole("user");
        bkUser.setLevel(1);
        bkUser.setExperience(0L);
        bkUser.setStatus(1);
        bkUser.setIsVerified(0);
        bkUser.setLoginCount(0L);

        BkUser saved = bkUserRepository.save(bkUser);
        log.info("创建后台用户记录成功: userId={}, username={}", userId, username);
        return saved;
    }

    /**
     * 根据用户ID查找后台用户
     */
    public Optional<BkUser> findByUserId(Long userId) {
        return bkUserRepository.findByUserId(userId);
    }

    /**
     * 根据用户ID查找普通用户信息（从users表）
     */
    public Optional<Map<String, Object>> findRegularUserById(Long userId) {
        String sql = """
            SELECT id, username, nickname, avatar, email, phone, gender, birthday,
                   signature, location, status, created_at, updated_at
            FROM users WHERE id = ?
            """;

        try {
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sql, userId);
            return results.isEmpty() ? Optional.empty() : Optional.of(results.get(0));
        } catch (Exception e) {
            log.error("查询普通用户信息失败: userId={}", userId, e);
            return Optional.empty();
        }
    }

    /**
     * 根据用户名查找后台用户
     */
    public Optional<BkUser> findByUsername(String username) {
        return bkUserRepository.findByUsername(username);
    }

    /**
     * 更新用户登录信息
     */
    @Transactional
    public void updateLoginInfo(Long userId, String ipAddress, String deviceInfo, String location) {
        Optional<BkUser> bkUserOpt = bkUserRepository.findByUserId(userId);
        if (bkUserOpt.isPresent()) {
            BkUser bkUser = bkUserOpt.get();
            bkUser.setLastLoginAt(LocalDateTime.now());
            bkUser.setIpAddress(ipAddress);
            bkUser.setDeviceInfo(deviceInfo);
            bkUser.setLocation(location);
            bkUser.setLoginCount(bkUser.getLoginCount() + 1);
            bkUserRepository.save(bkUser);
        }
    }

    /**
     * 更新用户等级和经验值
     */
    @Transactional
    public void updateLevelAndExperience(Long userId, Integer level, Long experience) {
        Optional<BkUser> bkUserOpt = bkUserRepository.findByUserId(userId);
        if (bkUserOpt.isPresent()) {
            BkUser bkUser = bkUserOpt.get();
            bkUser.setLevel(level);
            bkUser.setExperience(experience);
            bkUserRepository.save(bkUser);
            log.info("更新用户等级和经验值: userId={}, level={}, experience={}", userId, level, experience);
        }
    }

    /**
     * 更新用户实名认证状态
     */
    @Transactional
    public void updateVerificationStatus(Long userId, boolean isVerified) {
        Optional<BkUser> bkUserOpt = bkUserRepository.findByUserId(userId);
        if (bkUserOpt.isPresent()) {
            BkUser bkUser = bkUserOpt.get();
            bkUser.setIsVerified(isVerified ? 1 : 0);
            if (isVerified) {
                bkUser.setVerifiedAt(LocalDateTime.now());
            }
            bkUserRepository.save(bkUser);
            log.info("更新用户实名认证状态: userId={}, isVerified={}", userId, isVerified);
        }
    }

    /**
     * 更新用户状态
     */
    @Transactional
    public void updateUserStatus(Long userId, Integer status) {
        Optional<BkUser> bkUserOpt = bkUserRepository.findByUserId(userId);
        if (bkUserOpt.isPresent()) {
            BkUser bkUser = bkUserOpt.get();
            bkUser.setStatus(status);
            bkUserRepository.save(bkUser);
            log.info("更新用户状态: userId={}, status={}", userId, status);
        }
    }

    /**
     * 更新用户角色
     */
    @Transactional
    public void updateUserRole(Long userId, String role) {
        Optional<BkUser> bkUserOpt = bkUserRepository.findByUserId(userId);
        if (bkUserOpt.isPresent()) {
            BkUser bkUser = bkUserOpt.get();
            bkUser.setRole(role);
            bkUserRepository.save(bkUser);
            log.info("更新用户角色: userId={}, role={}", userId, role);
        }
    }

    /**
     * 分页查询后台用户
     */
    public Page<BkUser> findUsers(Pageable pageable, String role, Integer status, Integer isVerified) {
        Specification<BkUser> spec = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (role != null && !role.isEmpty()) {
                predicates.add(criteriaBuilder.equal(root.get("role"), role));
            }

            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }

            if (isVerified != null) {
                predicates.add(criteriaBuilder.equal(root.get("isVerified"), isVerified));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };

        return bkUserRepository.findAll(spec, pageable);
    }

    /**
     * 获取用户统计信息
     */
    public UserStats getUserStats() {
        long totalUsers = bkUserRepository.count();
        long verifiedUsers = bkUserRepository.countByIsVerified(1);
        long activeUsers = bkUserRepository.countByStatus(1);
        long vipUsers = bkUserRepository.countByRole("vip");
        long creatorUsers = bkUserRepository.countByRole("creator");
        long merchantUsers = bkUserRepository.countByRole("merchant");

        return new UserStats(totalUsers, verifiedUsers, activeUsers, vipUsers, creatorUsers, merchantUsers);
    }

    /**
     * 用户统计数据类
     */
    public static class UserStats {
        public final long totalUsers;
        public final long verifiedUsers;
        public final long activeUsers;
        public final long vipUsers;
        public final long creatorUsers;
        public final long merchantUsers;

        public UserStats(long totalUsers, long verifiedUsers, long activeUsers,
                        long vipUsers, long creatorUsers, long merchantUsers) {
            this.totalUsers = totalUsers;
            this.verifiedUsers = verifiedUsers;
            this.activeUsers = activeUsers;
            this.vipUsers = vipUsers;
            this.creatorUsers = creatorUsers;
            this.merchantUsers = merchantUsers;
        }
    }
}