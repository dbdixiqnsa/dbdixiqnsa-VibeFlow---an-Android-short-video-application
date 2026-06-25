package com.tiktok.admin.controller;

import com.tiktok.admin.service.DashboardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 仪表板管理控制器 - 增强版
 */
@Slf4j
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    /**
     * 获取仪表板统计数据
     */
    @GetMapping("/stats")
    public ResponseEntity<?> getDashboardStats() {
        try {
            Map<String, Object> stats = dashboardService.getDashboardStats();
            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            log.error("获取仪表板统计数据失败", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "获取统计数据失败", "message", e.getMessage()));
        }
    }

    /**
     * 获取用户统计数据（用于图表）
     */
    @GetMapping("/stats/users")
    public ResponseEntity<?> getUserStats() {
        try {
            Map<String, Object> userStats = dashboardService.getUserStats();
            return ResponseEntity.ok(userStats);
        } catch (Exception e) {
            log.error("获取用户统计数据失败", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "获取用户统计数据失败", "message", e.getMessage()));
        }
    }

    /**
     * 获取视频统计数据（用于图表）
     */
    @GetMapping("/stats/videos")
    public ResponseEntity<?> getVideoStats() {
        try {
            Map<String, Object> videoStats = dashboardService.getVideoStats();
            return ResponseEntity.ok(videoStats);
        } catch (Exception e) {
            log.error("获取视频统计数据失败", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "获取视频统计数据失败", "message", e.getMessage()));
        }
    }

    /**
     * 获取互动统计数据（用于图表）
     */
    @GetMapping("/stats/interactions")
    public ResponseEntity<?> getInteractionStats() {
        try {
            Map<String, Object> interactionStats = dashboardService.getInteractionStats();
            return ResponseEntity.ok(interactionStats);
        } catch (Exception e) {
            log.error("获取互动统计数据失败", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "获取互动统计数据失败", "message", e.getMessage()));
        }
    }

    /**
     * 获取订单统计数据（用于图表）
     */
    @GetMapping("/stats/orders")
    public ResponseEntity<?> getOrderStats() {
        try {
            Map<String, Object> orderStats = dashboardService.getOrderStats();
            return ResponseEntity.ok(orderStats);
        } catch (Exception e) {
            log.error("获取订单统计数据失败", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "获取订单统计数据失败", "message", e.getMessage()));
        }
    }

    /**
     * 获取商家/店铺统计数据（用于图表）
     */
    @GetMapping("/stats/stores")
    public ResponseEntity<?> getStoreStats() {
        try {
            Map<String, Object> storeStats = dashboardService.getStoreStats();
            return ResponseEntity.ok(storeStats);
        } catch (Exception e) {
            log.error("获取商家统计数据失败", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "获取商家统计数据失败", "message", e.getMessage()));
        }
    }

    /**
     * 获取系统状态信息
     */
    @GetMapping("/system/status")
    public ResponseEntity<?> getSystemStatus() {
        try {
            Map<String, Object> systemStatus = dashboardService.getSystemStatus();
            return ResponseEntity.ok(systemStatus);
        } catch (Exception e) {
            log.error("获取系统状态失败", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "获取系统状态失败", "message", e.getMessage()));
        }
    }
}