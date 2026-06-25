package com.tiktok.admin.controller;

import com.tiktok.admin.service.ReportsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 后台举报管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
public class ReportsController {

    private final ReportsService reportsService;

    /**
     * 获取举报列表（分页）
     */
    @GetMapping
    public ResponseEntity<?> getReports(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer reason,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "created_at") String sortBy,
            @RequestParam(defaultValue = "desc") String sortOrder) {

        try {
            // 构建排序
            Sort.Direction direction = "asc".equalsIgnoreCase(sortOrder) ? Sort.Direction.ASC : Sort.Direction.DESC;
            Sort sort = Sort.by(direction, "createdAt");

            Pageable pageable = PageRequest.of(page, size, sort);
            Page<Map<String, Object>> reportsPage = reportsService.getReportsPage(pageable, type, status, reason, keyword);

            // 格式化响应
            List<Map<String, Object>> reports = reportsPage.getContent().stream()
                .map(this::formatReportData)
                .collect(Collectors.toList());

            return ResponseEntity.ok(Map.of(
                "data", reports,
                "total", reportsPage.getTotalElements(),
                "page", reportsPage.getNumber(),
                "size", reportsPage.getSize(),
                "totalPages", reportsPage.getTotalPages()
            ));

        } catch (Exception e) {
            log.error("Failed to get reports page", e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取举报列表失败: " + e.getMessage()));
        }
    }

    /**
     * 获取举报详情
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getReportDetail(@PathVariable Long id) {
        try {
            Map<String, Object> reportDetail = reportsService.getReportDetail(id);
            if (reportDetail == null) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(formatReportDetail(reportDetail));

        } catch (Exception e) {
            log.error("Failed to get report detail: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取举报详情失败: " + e.getMessage()));
        }
    }

    /**
     * 处理举报
     */
    @PostMapping("/{id}/handle")
    public ResponseEntity<?> handleReport(
            @PathVariable Long id,
            @RequestBody HandleReportRequest request) {

        try {
            Long currentUserId = getCurrentUserId();
            Map<String, Object> result = reportsService.handleReport(
                id,
                request.getStatus(),
                request.getHandleResult(),
                request.getPenalty(),
                currentUserId
            );

            return ResponseEntity.ok(Map.of(
                "message", "举报处理成功",
                "data", formatReportData(result)
            ));

        } catch (Exception e) {
            log.error("Failed to handle report: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "处理举报失败: " + e.getMessage()));
        }
    }

    /**
     * 视频下架
     */
    @PutMapping("/{id}/video/offline")
    public ResponseEntity<?> offlineVideo(
            @PathVariable Long id,
            @RequestBody VideoActionRequest request) {

        try {
            Long currentUserId = getCurrentUserId();
            Map<String, Object> result = reportsService.offlineVideo(request.getVideoId(), currentUserId);

            return ResponseEntity.ok(Map.of(
                "message", "视频下架成功",
                "data", result
            ));

        } catch (Exception e) {
            log.error("Failed to offline video: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "视频下架失败: " + e.getMessage()));
        }
    }

    /**
     * 视频删除
     */
    @DeleteMapping("/{id}/video")
    public ResponseEntity<?> deleteVideo(
            @PathVariable Long id,
            @RequestBody VideoActionRequest request) {

        try {
            Long currentUserId = getCurrentUserId();
            Map<String, Object> result = reportsService.deleteVideo(request.getVideoId(), currentUserId);

            return ResponseEntity.ok(Map.of(
                "message", "视频删除成功",
                "data", result
            ));

        } catch (Exception e) {
            log.error("Failed to delete video: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "视频删除失败: " + e.getMessage()));
        }
    }

    /**
     * 编辑视频信息
     */
    @PutMapping("/{id}/video")
    public ResponseEntity<?> updateVideo(
            @PathVariable Long id,
            @RequestBody VideoUpdateRequest request) {

        try {
            Long currentUserId = getCurrentUserId();
            Map<String, Object> result = reportsService.updateVideo(
                request.getVideoId(),
                request.getTitle(),
                request.getDescription(),
                currentUserId
            );

            return ResponseEntity.ok(Map.of(
                "message", "视频信息更新成功",
                "data", result
            ));

        } catch (Exception e) {
            log.error("Failed to update video: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "视频信息更新失败: " + e.getMessage()));
        }
    }

    /**
     * 封禁用户
     */
    @PostMapping("/{id}/ban-user")
    public ResponseEntity<?> banUser(
            @PathVariable Long id,
            @RequestBody BanUserRequest request) {

        try {
            Long currentUserId = getCurrentUserId();
            Map<String, Object> result = reportsService.banUser(request.getUserId(), currentUserId);

            return ResponseEntity.ok(Map.of(
                "message", "用户封禁成功",
                "data", result
            ));

        } catch (Exception e) {
            log.error("Failed to ban user: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "用户封禁失败: " + e.getMessage()));
        }
    }

    /**
     * 恢复用户
     */
    @PostMapping("/{id}/unban-user")
    public ResponseEntity<?> unbanUser(
            @PathVariable Long id,
            @RequestBody BanUserRequest request) {

        try {
            Long currentUserId = getCurrentUserId();
            Map<String, Object> result = reportsService.unbanUser(request.getUserId(), currentUserId);

            return ResponseEntity.ok(Map.of(
                "message", "用户恢复成功",
                "data", result
            ));

        } catch (Exception e) {
            log.error("Failed to unban user: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "用户恢复失败: " + e.getMessage()));
        }
    }

    /**
     * 恢复视频上架
     */
    @PutMapping("/{id}/video/restore")
    public ResponseEntity<?> restoreVideo(
            @PathVariable Long id,
            @RequestBody VideoActionRequest request) {

        try {
            Long currentUserId = getCurrentUserId();
            Map<String, Object> result = reportsService.restoreVideo(request.getVideoId(), currentUserId);

            return ResponseEntity.ok(Map.of(
                "message", "视频恢复成功",
                "data", result
            ));

        } catch (Exception e) {
            log.error("Failed to restore video: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "视频恢复失败: " + e.getMessage()));
        }
    }

    /**
     * 获取视频详情（用于编辑）
     */
    @GetMapping("/video/{videoId}")
    public ResponseEntity<?> getVideoDetail(@PathVariable Long videoId) {
        try {
            Map<String, Object> videoDetail = reportsService.getVideoDetail(videoId);
            if (videoDetail == null) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(videoDetail);

        } catch (Exception e) {
            log.error("Failed to get video detail: {}", videoId, e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取视频详情失败: " + e.getMessage()));
        }
    }

    /**
     * 获取当前登录用户ID
     */
    private Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Long) {
            return (Long) authentication.getPrincipal();
        }
        return 1L; // 默认管理员ID
    }

    /**
     * 格式化举报数据
     */
    private Map<String, Object> formatReportData(Map<String, Object> report) {
        Map<String, Object> result = new HashMap<>();
        result.put("id", report.getOrDefault("id", 0));
        result.put("reporterId", report.getOrDefault("reporterId", 0));
        result.put("type", report.getOrDefault("type", 0));
        result.put("typeName", report.getOrDefault("typeName", "未知"));
        result.put("targetId", report.getOrDefault("targetId", 0));
        result.put("reason", report.getOrDefault("reason", 0));
        result.put("reasonName", report.getOrDefault("reasonName", "未知"));
        result.put("description", report.getOrDefault("description", ""));
        result.put("status", report.getOrDefault("status", 0));
        result.put("statusName", report.getOrDefault("statusName", "待处理"));
        result.put("handleResult", report.getOrDefault("handleResult", ""));
        result.put("penalty", report.getOrDefault("penalty", 0));
        result.put("penaltyName", report.getOrDefault("penaltyName", "无"));
        result.put("createdAt", report.getOrDefault("createdAt", ""));

        // 返回target信息用于列表展示封面和标题
        if (report.containsKey("target")) {
            result.put("target", report.get("target"));
        }

        return result;
    }

    /**
     * 格式化举报详情数据
     */
    private Map<String, Object> formatReportDetail(Map<String, Object> report) {
        // 确保target信息被正确返回
        if (report.containsKey("target") && report.get("target") instanceof Map) {
            Map<String, Object> target = (Map<String, Object>) report.get("target");
            // 确保视频信息包含videoUrl
            if ("video".equals(target.get("type"))) {
                // target中已经包含了videoUrl，这里不需要额外处理
            }
        }
        return report;
    }

    // Request DTOs
    public static class HandleReportRequest {
        private Integer status;
        private String handleResult;
        private Integer penalty;

        public Integer getStatus() { return status; }
        public void setStatus(Integer status) { this.status = status; }
        public String getHandleResult() { return handleResult; }
        public void setHandleResult(String handleResult) { this.handleResult = handleResult; }
        public Integer getPenalty() { return penalty; }
        public void setPenalty(Integer penalty) { this.penalty = penalty; }
    }

    public static class VideoActionRequest {
        private Long videoId;

        public Long getVideoId() { return videoId; }
        public void setVideoId(Long videoId) { this.videoId = videoId; }
    }

    public static class VideoUpdateRequest {
        private Long videoId;
        private String title;
        private String description;

        public Long getVideoId() { return videoId; }
        public void setVideoId(Long videoId) { this.videoId = videoId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
    }

    public static class BanUserRequest {
        private Long userId;

        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }
    }
}
