package com.tiktok.admin.controller;

import com.tiktok.admin.entity.UserRateLimit;
import com.tiktok.admin.repository.UserRateLimitRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户管理控制器
 */
@RestController
@RequestMapping("/api/admin/user-rate-limit")
public class UserRateLimitController {

    @Autowired
    private UserRateLimitRepository userRateLimitRepository;

    /**
     * 获取所有限流配置
     */
    @GetMapping("/list")
    public ResponseEntity<Map<String, Object>> getRateLimits(
            @RequestParam(required = false) Integer isActive,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<UserRateLimit> limits;
        
        if (isActive != null) {
            limits = userRateLimitRepository.findByIsActive(isActive, pageRequest);
        } else {
            limits = userRateLimitRepository.findAll(pageRequest);
        }
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("data", limits.getContent());
        result.put("total", limits.getTotalElements());
        
        return ResponseEntity.ok(result);
    }

    /**
     * 获取用户限流配置
     */
    @GetMapping("/user/{userId}")
    public ResponseEntity<Map<String, Object>> getUserRateLimit(@PathVariable Long userId) {
        
        UserRateLimit limit = userRateLimitRepository.findByUserId(userId).orElse(null);
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("data", limit);
        
        return ResponseEntity.ok(result);
    }

    /**
     * 设置用户限流
     */
    @PostMapping("/set/{userId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> setRateLimit(
            @PathVariable Long userId,
            @RequestParam Double level,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endedAt,
            @RequestParam Long operatorId) {
        
        // 验证限流等级
        if (level != 1.0 && level != 0.8 && level != 0.5 && level != 0.2 && level != 0.0) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", 400);
            error.put("message", "无效的限流等级（1.0/0.8/0.5/0.2/0.0）");
            return ResponseEntity.badRequest().body(error);
        }
        
        // 查询或创建限流配置
        UserRateLimit limit = userRateLimitRepository.findByUserId(userId).orElse(new UserRateLimit());
        limit.setUserId(userId);
        limit.setRateLimitLevel(level);
        limit.setReason(reason);
        limit.setOperatorId(operatorId);
        limit.setEndedAt(endedAt);
        limit.setIsActive(1);
        
        userRateLimitRepository.save(limit);
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "限流设置成功");
        result.put("data", limit);
        
        return ResponseEntity.ok(result);
    }

    /**
     * 解除用户限流
     */
    @PostMapping("/remove/{userId}")
    @Transactional
    public ResponseEntity<Map<String, Object>> removeRateLimit(
            @PathVariable Long userId,
            @RequestParam Long operatorId) {
        
        int updated = userRateLimitRepository.disableRateLimit(userId);
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", updated > 0 ? "限流已解除" : "用户无限流配置");
        
        return ResponseEntity.ok(result);
    }

    /**
     * 获取限流统计
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getRateLimitStats() {
        
        long activeCount = userRateLimitRepository.countByIsActive(1);
        long inactiveCount = userRateLimitRepository.countByIsActive(0);
        
        // 统计各等级数量
        List<UserRateLimit> activeLimits = userRateLimitRepository.findByIsActive(1);
        Map<String, Long> levelStats = new HashMap<>();
        levelStats.put("normal", activeLimits.stream().filter(l -> l.getRateLimitLevel() == 1.0).count());
        levelStats.put("light", activeLimits.stream().filter(l -> l.getRateLimitLevel() == 0.8).count());
        levelStats.put("medium", activeLimits.stream().filter(l -> l.getRateLimitLevel() == 0.5).count());
        levelStats.put("heavy", activeLimits.stream().filter(l -> l.getRateLimitLevel() == 0.2).count());
        levelStats.put("blocked", activeLimits.stream().filter(l -> l.getRateLimitLevel() == 0.0).count());
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        
        Map<String, Object> data = new HashMap<>();
        data.put("active", activeCount);
        data.put("inactive", inactiveCount);
        data.put("levelStats", levelStats);
        result.put("data", data);
        
        return ResponseEntity.ok(result);
    }
}
