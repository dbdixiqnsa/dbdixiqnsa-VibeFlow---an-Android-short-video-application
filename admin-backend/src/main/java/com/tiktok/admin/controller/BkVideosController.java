package com.tiktok.admin.controller;

import com.tiktok.admin.entity.Videos;
import com.tiktok.admin.service.BkVideosService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 后台视频管理控制器
 */
@RestController
@RequestMapping("/api/admin/videos")
@CrossOrigin(origins = "*", allowedHeaders = "*")
public class BkVideosController {

    private static final Logger logger = LoggerFactory.getLogger(BkVideosController.class);

    @Autowired
    private BkVideosService bkVideosService;

    /**
     * 测试接口
     */
    @GetMapping("/test")
    public ResponseEntity<Map<String, Object>> test() {
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "BkVideos API is working");
        return ResponseEntity.ok(result);
    }

    /**
     * 分页获取视频列表
     */
    @GetMapping("/list")
    public ResponseEntity<Map<String, Object>> getVideoList(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer auditStatus,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {

        try {
            // 解析日期
            LocalDateTime start = parseDateTime(startDate, true);
            LocalDateTime end = parseDateTime(endDate, false);

            // 排序：按创建时间倒序
            PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

            Page<Videos> videoPage = bkVideosService.searchVideos(
                    keyword, status, auditStatus, start, end, pageRequest);

            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "success");
            result.put("data", videoPage.getContent().stream().map(this::convertVideoToMap).collect(Collectors.toList()));
            result.put("total", videoPage.getTotalElements());
            result.put("page", page);
            result.put("size", size);

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            logger.error("获取视频列表失败", e);
            Map<String, Object> error = new HashMap<>();
            error.put("code", 500);
            error.put("message", "获取视频列表失败: " + e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * 获取视频详情
     */
    @GetMapping("/{videoId}")
    public ResponseEntity<Map<String, Object>> getVideoDetail(@PathVariable Long videoId) {
        return bkVideosService.getVideoById(videoId)
                .map(video -> {
                    Map<String, Object> result = new HashMap<>();
                    result.put("code", 200);
                    result.put("message", "success");
                    result.put("data", convertVideoToMap(video));
                    return ResponseEntity.ok(result);
                })
                .orElseGet(() -> {
                    Map<String, Object> error = new HashMap<>();
                    error.put("code", 404);
                    error.put("message", "视频不存在");
                    return ResponseEntity.status(404).body(error);
                });
    }

    /**
     * 更新视频信息
     */
    @PutMapping("/{videoId}")
    public ResponseEntity<Map<String, Object>> updateVideo(
            @PathVariable Long videoId,
            @RequestBody Map<String, Object> request) {

        try {
            String title = (String) request.get("title");
            String description = (String) request.get("description");

            Videos video = bkVideosService.updateVideo(videoId, title, description);

            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "更新成功");
            result.put("data", convertVideoToMap(video));

            return ResponseEntity.ok(result);
        } catch (RuntimeException e) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", 404);
            error.put("message", e.getMessage());
            return ResponseEntity.status(404).body(error);
        } catch (Exception e) {
            logger.error("更新视频失败", e);
            Map<String, Object> error = new HashMap<>();
            error.put("code", 500);
            error.put("message", "更新失败: " + e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * 下架视频
     */
    @PostMapping("/{videoId}/take-down")
    public ResponseEntity<Map<String, Object>> takeDownVideo(
            @PathVariable Long videoId,
            @RequestBody Map<String, Object> request) {

        try {
            Long operatorId = parseLong(request.get("operatorId"));
            String reason = (String) request.get("reason");

            boolean success = bkVideosService.takeDownVideo(videoId, operatorId, reason);

            Map<String, Object> result = new HashMap<>();
            result.put("code", success ? 200 : 500);
            result.put("message", success ? "下架成功" : "下架失败");
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            logger.error("下架视频失败", e);
            Map<String, Object> error = new HashMap<>();
            error.put("code", 500);
            error.put("message", "下架失败: " + e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * 恢复上架视频
     */
    @PostMapping("/{videoId}/restore")
    public ResponseEntity<Map<String, Object>> restoreVideo(
            @PathVariable Long videoId,
            @RequestBody Map<String, Object> request) {

        try {
            Long operatorId = parseLong(request.get("operatorId"));

            boolean success = bkVideosService.restoreVideo(videoId, operatorId);

            Map<String, Object> result = new HashMap<>();
            result.put("code", success ? 200 : 500);
            result.put("message", success ? "恢复上架成功" : "恢复上架失败");
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            logger.error("恢复上架视频失败", e);
            Map<String, Object> error = new HashMap<>();
            error.put("code", 500);
            error.put("message", "恢复上架失败: " + e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * 删除视频
     */
    @DeleteMapping("/{videoId}")
    public ResponseEntity<Map<String, Object>> deleteVideo(@PathVariable Long videoId) {
        try {
            boolean success = bkVideosService.deleteVideo(videoId);

            Map<String, Object> result = new HashMap<>();
            result.put("code", success ? 200 : 500);
            result.put("message", success ? "删除成功" : "删除失败");
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            logger.error("删除视频失败", e);
            Map<String, Object> error = new HashMap<>();
            error.put("code", 500);
            error.put("message", "删除失败: " + e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * 获取视频统计
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats() {
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("total", bkVideosService.countVideos());
        return ResponseEntity.ok(result);
    }

    // ==================== 工具方法 ====================

    private Map<String, Object> convertVideoToMap(Videos video) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", video.getId());
        map.put("userId", video.getUserId());
        map.put("title", video.getTitle());
        map.put("description", video.getDescription());
        map.put("cover", video.getCover());
        map.put("videoUrl", video.getVideoUrl());
        map.put("duration", video.getDuration());
        map.put("size", video.getSize());
        map.put("width", video.getWidth());
        map.put("height", video.getHeight());
        map.put("format", video.getFormat());
        map.put("tags", video.getTags());
        map.put("privacy", video.getPrivacy());
        // 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除
        map.put("status", video.getStatus());
        // 审核状态：0-待审核，1-审核中，2-通过，3-拒绝
        map.put("auditStatus", video.getAuditStatus());
        map.put("auditTime", video.getAuditTime());
        map.put("auditAdminId", video.getAuditAdminId());
        map.put("auditReason", video.getAuditReason());
        map.put("viewCount", video.getViewCount());
        map.put("likeCount", video.getLikeCount());
        map.put("commentCount", video.getCommentCount());
        map.put("shareCount", video.getShareCount());
        map.put("createdAt", video.getCreatedAt());
        map.put("updatedAt", video.getUpdatedAt());
        return map;
    }

    private LocalDateTime parseDateTime(String dateStr, boolean isStart) {
        if (dateStr == null || dateStr.isEmpty()) {
            return null;
        }
        if (dateStr.contains("T")) {
            return LocalDateTime.parse(dateStr);
        } else {
            return LocalDateTime.parse(dateStr + (isStart ? "T00:00:00" : "T23:59:59"));
        }
    }

    private Long parseLong(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Integer) {
            return ((Integer) obj).longValue();
        } else if (obj instanceof Long) {
            return (Long) obj;
        } else {
            try {
                return Long.parseLong(obj.toString());
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }
}
