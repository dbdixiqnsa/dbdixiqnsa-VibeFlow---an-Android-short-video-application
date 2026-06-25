package com.tiktok.admin.controller;

import com.tiktok.admin.entity.Videos;
import com.tiktok.admin.entity.VideoAudit;
import com.tiktok.admin.entity.Users;
import com.tiktok.admin.repository.VideosRepository;
import com.tiktok.admin.repository.VideoAuditRepository;
import com.tiktok.admin.repository.UsersRepository;
import com.tiktok.admin.service.VideoTagService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.cors.CorsConfiguration;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 视频审核管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/video-audit")
@CrossOrigin(origins = "*", allowedHeaders = "*", methods = {RequestMethod.GET, RequestMethod.POST, RequestMethod.OPTIONS}, allowCredentials = "false")
public class VideoAuditController {

    @Autowired
    private VideoAuditRepository videoAuditRepository;

    @Autowired
    private VideosRepository videosRepository;

    @Autowired
    private UsersRepository usersRepository;

    @Autowired
    private VideoTagService videoTagService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 测试接口
     */
    @GetMapping("/test")
    public ResponseEntity<Map<String, Object>> test() {
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "Video audit API is working");
        return ResponseEntity.ok(result);
    }

    /**
     * 获取待审核视频列表（包含视频详细信息）
     */
    @GetMapping("/pending")
    public ResponseEntity<Map<String, Object>> getPendingAudits(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<VideoAudit> audits = videoAuditRepository.findByAuditStatus(VideoAudit.STATUS_PENDING, pageRequest);
        
        // 转换为包含视频详情的列表
        List<Map<String, Object>> auditList = new ArrayList<>();
        for (VideoAudit audit : audits.getContent()) {
            Map<String, Object> auditMap = new HashMap<>();
            auditMap.put("id", audit.getId());
            auditMap.put("videoId", audit.getVideoId());
            auditMap.put("userId", audit.getUserId());
            auditMap.put("auditStatus", audit.getAuditStatus());
            auditMap.put("auditType", audit.getAuditType());
            // 同时返回 createTime 和 createdAt 以兼容前端
            auditMap.put("createTime", audit.getCreatedAt());
            auditMap.put("createdAt", audit.getCreatedAt());
            auditMap.put("updatedAt", audit.getUpdatedAt());
            
            // 获取视频详细信息
            Videos video = videosRepository.findById(audit.getVideoId()).orElse(null);
            if (video != null) {
                auditMap.put("title", video.getTitle());
                auditMap.put("description", video.getDescription());
                auditMap.put("cover", video.getCover());
                auditMap.put("videoUrl", video.getVideoUrl());
                auditMap.put("duration", video.getDuration());
                auditMap.put("size", video.getSize());
                auditMap.put("width", video.getWidth());
                auditMap.put("height", video.getHeight());
                auditMap.put("format", video.getFormat());
                auditMap.put("tags", video.getTags());
                auditMap.put("status", video.getStatus());
                auditMap.put("privacy", video.getPrivacy());
                auditMap.put("viewCount", video.getViewCount());
                auditMap.put("likeCount", video.getLikeCount());
                auditMap.put("commentCount", video.getCommentCount());
                auditMap.put("shareCount", video.getShareCount());
                // 同时返回 createTime 和 createdAt 以兼容前端
                auditMap.put("createTime", video.getCreatedAt());
                auditMap.put("createdAt", video.getCreatedAt());
            }
            
            auditList.add(auditMap);
        }
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("data", auditList);
        result.put("total", audits.getTotalElements());
        result.put("page", page);
        result.put("size", size);
        
        return ResponseEntity.ok(result);
    }
    
    /**
     * 获取视频详情
     */
    @GetMapping("/video/{videoId}")
    public ResponseEntity<Map<String, Object>> getVideoDetail(@PathVariable Long videoId) {
        Videos video = videosRepository.findById(videoId).orElse(null);
        if (video == null) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", 404);
            error.put("message", "视频不存在");
            return ResponseEntity.notFound().build();
        }
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        
        Map<String, Object> videoData = new HashMap<>();
        videoData.put("id", video.getId());
        videoData.put("userId", video.getUserId());
        videoData.put("title", video.getTitle());
        videoData.put("description", video.getDescription());
        videoData.put("cover", video.getCover());
        videoData.put("videoUrl", video.getVideoUrl());
        videoData.put("duration", video.getDuration());
        videoData.put("size", video.getSize());
        videoData.put("width", video.getWidth());
        videoData.put("height", video.getHeight());
        videoData.put("fps", video.getFps());
        videoData.put("bitrate", video.getBitrate());
        videoData.put("format", video.getFormat());
        videoData.put("tags", video.getTags());
        videoData.put("privacy", video.getPrivacy());
        videoData.put("status", video.getStatus());
        videoData.put("auditStatus", video.getAuditStatus());
        videoData.put("auditTime", video.getAuditTime());
        videoData.put("auditAdminId", video.getAuditAdminId());
        videoData.put("auditReason", video.getAuditReason());
        videoData.put("viewCount", video.getViewCount());
        videoData.put("likeCount", video.getLikeCount());
        videoData.put("commentCount", video.getCommentCount());
        videoData.put("shareCount", video.getShareCount());
        // 同时返回 createTime 和 createdAt 以兼容前端
        videoData.put("createTime", video.getCreatedAt());
        videoData.put("createdAt", video.getCreatedAt());
        videoData.put("updatedAt", video.getUpdatedAt());
        
        result.put("data", videoData);
        
        return ResponseEntity.ok(result);
    }

    /**
     * 获取所有审核记录（包含视频详细信息）
     */
    @GetMapping("/list")
    public ResponseEntity<Map<String, Object>> getAllAudits(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        
        try {
            PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
            Page<VideoAudit> audits;
            
            // 解析日期时间字符串，支持 datetime-local 格式 (YYYY-MM-DDTHH:mm:ss) 和纯日期格式 (YYYY-MM-DD)
            LocalDateTime start = null;
            LocalDateTime end = null;
            
            if (startDate != null && !startDate.isEmpty()) {
                if (startDate.contains("T")) {
                    // datetime-local 格式
                    start = LocalDateTime.parse(startDate);
                } else {
                    // 纯日期格式
                    start = LocalDateTime.parse(startDate + "T00:00:00");
                }
            }
            
            if (endDate != null && !endDate.isEmpty()) {
                if (endDate.contains("T")) {
                    // datetime-local 格式
                    end = LocalDateTime.parse(endDate);
                } else {
                    // 纯日期格式
                    end = LocalDateTime.parse(endDate + "T23:59:59");
                }
            }
            
            // 根据条件查询
            if (status != null) {
                if (start != null && end != null) {
                    // 按状态和日期范围查询
                    audits = videoAuditRepository.findByAuditStatusAndCreatedAtBetween(status, start, end, pageRequest);
                } else {
                    audits = videoAuditRepository.findByAuditStatus(status, pageRequest);
                }
            } else if (start != null && end != null) {
                // 仅按日期范围查询
                audits = videoAuditRepository.findByCreatedAtBetween(start, end, pageRequest);
            } else {
                audits = videoAuditRepository.findAll(pageRequest);
            }
            
            // 转换为包含视频详情的列表
            List<Map<String, Object>> auditList = new ArrayList<>();
            for (VideoAudit audit : audits.getContent()) {
                Map<String, Object> auditMap = new HashMap<>();
                auditMap.put("id", audit.getId());
                auditMap.put("videoId", audit.getVideoId());
                auditMap.put("userId", audit.getUserId());
                auditMap.put("auditStatus", audit.getAuditStatus());
                auditMap.put("auditResult", audit.getAuditResult());
                auditMap.put("rejectReason", audit.getRejectReason());
                auditMap.put("auditType", audit.getAuditType());
                auditMap.put("auditorId", audit.getAuditorId());
                // 同时返回 createTime、createdAt 和 auditTime 以兼容前端
                auditMap.put("createTime", audit.getCreatedAt());
                auditMap.put("createdAt", audit.getCreatedAt());
                auditMap.put("auditTime", audit.getCreatedAt());
                auditMap.put("updatedAt", audit.getUpdatedAt());
                
                // 获取视频详细信息
                Videos video = videosRepository.findById(audit.getVideoId()).orElse(null);
                if (video != null) {
                    auditMap.put("title", video.getTitle());
                    auditMap.put("description", video.getDescription());
                    auditMap.put("cover", video.getCover());
                    auditMap.put("videoUrl", video.getVideoUrl());
                    auditMap.put("duration", video.getDuration());
                    auditMap.put("size", video.getSize());
                    auditMap.put("width", video.getWidth());
                    auditMap.put("height", video.getHeight());
                    auditMap.put("format", video.getFormat());
                    auditMap.put("tags", video.getTags());
                    auditMap.put("status", video.getStatus());
                    auditMap.put("privacy", video.getPrivacy());
                    auditMap.put("viewCount", video.getViewCount());
                    auditMap.put("likeCount", video.getLikeCount());
                    auditMap.put("commentCount", video.getCommentCount());
                    auditMap.put("shareCount", video.getShareCount());
                    auditMap.put("createdAt", video.getCreatedAt());
                }
                
                auditList.add(auditMap);
            }
            
            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "success");
            result.put("data", auditList);
            result.put("total", audits.getTotalElements());
            
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            e.printStackTrace();
            Map<String, Object> error = new HashMap<>();
            error.put("code", 500);
            error.put("message", "Error: " + e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    /**
     * 审核视频
     * 前端调用格式: POST /api/admin/video-audit/{videoId}
     * 请求体: { status: 1-通过, 2-拒绝, reason?: 拒绝原因 }
     */
    @PostMapping("/{videoId}")
    public ResponseEntity<Map<String, Object>> auditVideo(
            @PathVariable Long videoId,
            @RequestBody Map<String, Object> request) {
        
        Integer action = (Integer) request.get("status");
        String reason = (String) request.get("reason");
        
        // 处理 auditorId，可能是 Integer 或 Long
        Long auditorId = null;
        Object auditorIdObj = request.get("auditorId");
        if (auditorIdObj != null) {
            if (auditorIdObj instanceof Integer) {
                auditorId = ((Integer) auditorIdObj).longValue();
            } else if (auditorIdObj instanceof Long) {
                auditorId = (Long) auditorIdObj;
            }
        }
        
        // action: 1-通过，2-拒绝
        if (action == null || (action != 1 && action != 2)) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", 400);
            error.put("message", "无效的审核操作");
            return ResponseEntity.badRequest().body(error);
        }
        
        // 查询视频
        Videos video = videosRepository.findById(videoId).orElse(null);
        if (video == null) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", 404);
            error.put("message", "视频不存在");
            return ResponseEntity.notFound().build();
        }
        
        // 创建或更新审核记录
        VideoAudit audit = videoAuditRepository.findByVideoId(videoId).orElse(new VideoAudit());
        audit.setVideoId(videoId);
        audit.setUserId(video.getUserId());
        if (auditorId != null) {
            audit.setAuditorId(auditorId);
        }
        audit.setAuditStatus(action == 1 ? VideoAudit.STATUS_APPROVED : VideoAudit.STATUS_REJECTED);
        audit.setAuditResult(action == 1 ? "审核通过" : "审核拒绝");
        audit.setRejectReason(action == 2 ? reason : null);
        
        videoAuditRepository.save(audit);
        
        // 更新视频审核状态
        video.setStatus(2); // 视频处理已完成（无论通过还是拒绝）
        // video_audits表: 0-待审核,1-通过,2-拒绝; videos表: 0-待审核,1-审核中,2-通过,3-拒绝
        video.setAuditStatus(action == 1 ? 2 : 3); // 通过=2, 拒绝=3
        // 审核通过时清空拒绝原因
        if (action == 1) {
            video.setAuditReason(null);
        }
        video.setAuditTime(LocalDateTime.now());
        if (auditorId != null) {
            video.setAuditAdminId(auditorId);
        }
        if (action == 2 && reason != null) {
            video.setAuditReason(reason);
        }
        videosRepository.save(video);

        // 审核通过时，更新用户的发布视频数量
        if (action == 1 && video.getUserId() != null) {
            Users user = usersRepository.findById(video.getUserId()).orElse(null);
            if (user != null) {
                user.setVideoCount((user.getVideoCount() == null ? 0L : user.getVideoCount()) + 1);
                usersRepository.save(user);
            }
        }

        // 审核通过时，增加视频标签的使用次数
        if (action == 1 && video.getTags() != null && !video.getTags().isEmpty()) {
            try {
                List<String> tagList = objectMapper.readValue(video.getTags(), new TypeReference<List<String>>() {});
                videoTagService.incrementUsageCountByNames(tagList);
            } catch (Exception e) {
                log.error("解析视频标签失败: videoId={}, tags={}", videoId, video.getTags(), e);
            }
        }
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", action == 1 ? "审核通过" : "审核拒绝");
        result.put("data", audit);
        
        return ResponseEntity.ok(result);
    }

    /**
     * 批量审核
     * 前端调用格式: POST /api/admin/video-audit/batch-audit
     * 请求体: { videoIds: [], status: 1-通过, 2-拒绝, reason?: 拒绝原因, auditorId: 管理员ID }
     */
    @PostMapping("/batch-audit")
    public ResponseEntity<Map<String, Object>> batchAudit(
            @RequestBody Map<String, Object> request) {
        
        // 处理 videoIds，可能是 Integer 或 Long 列表
        @SuppressWarnings("unchecked")
        java.util.List<Object> videoIdsObj = (java.util.List<Object>) request.get("videoIds");
        java.util.List<Long> videoIds = new java.util.ArrayList<>();
        if (videoIdsObj != null) {
            for (Object obj : videoIdsObj) {
                if (obj instanceof Integer) {
                    videoIds.add(((Integer) obj).longValue());
                } else if (obj instanceof Long) {
                    videoIds.add((Long) obj);
                }
            }
        }
        
        Integer action = (Integer) request.get("status");
        String reason = (String) request.get("reason");
        Long auditorId = request.get("auditorId") != null ? 
            Long.valueOf(request.get("auditorId").toString()) : null;
        
        if (videoIds == null || videoIds.isEmpty()) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", 400);
            error.put("message", "请选择要审核的视频");
            return ResponseEntity.badRequest().body(error);
        }
        
        if (action == null || (action != 1 && action != 2)) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", 400);
            error.put("message", "无效的审核操作");
            return ResponseEntity.badRequest().body(error);
        }
        
        int successCount = 0;
        for (Long videoId : videoIds) {
            try {
                Videos video = videosRepository.findById(videoId).orElse(null);
                if (video == null) continue;
                
                // 创建或更新审核记录
                VideoAudit audit = videoAuditRepository.findByVideoId(videoId).orElse(new VideoAudit());
                audit.setVideoId(videoId);
                audit.setUserId(video.getUserId());
                if (auditorId != null) {
                    audit.setAuditorId(auditorId);
                }
                audit.setAuditStatus(action == 1 ? VideoAudit.STATUS_APPROVED : VideoAudit.STATUS_REJECTED);
                audit.setAuditResult(action == 1 ? "批量审核通过" : "批量审核拒绝");
                audit.setRejectReason(action == 2 ? reason : null);
                
                videoAuditRepository.save(audit);
                
                // 更新视频审核状态
                video.setStatus(2); // 视频处理已完成（无论通过还是拒绝）
                // video_audits表: 0-待审核,1-通过,2-拒绝; videos表: 0-待审核,1-审核中,2-通过,3-拒绝
                video.setAuditStatus(action == 1 ? 2 : 3); // 通过=2, 拒绝=3
                // 审核通过时清空拒绝原因
                if (action == 1) {
                    video.setAuditReason(null);
                }
                video.setAuditTime(LocalDateTime.now());
                if (auditorId != null) {
                    video.setAuditAdminId(auditorId);
                }
                if (action == 2 && reason != null) {
                    video.setAuditReason(reason);
                }
                videosRepository.save(video);

                // 审核通过时，更新用户的发布视频数量
                if (action == 1 && video.getUserId() != null) {
                    Users user = usersRepository.findById(video.getUserId()).orElse(null);
                    if (user != null) {
                        user.setVideoCount((user.getVideoCount() == null ? 0L : user.getVideoCount()) + 1);
                        usersRepository.save(user);
                    }
                }

                // 审核通过时，增加视频标签的使用次数
                if (action == 1 && video.getTags() != null && !video.getTags().isEmpty()) {
                    try {
                        List<String> tagList = objectMapper.readValue(video.getTags(), new TypeReference<List<String>>() {});
                        videoTagService.incrementUsageCountByNames(tagList);
                    } catch (Exception e) {
                        log.error("解析视频标签失败: videoId={}, tags={}", videoId, video.getTags(), e);
                    }
                }

                successCount++;
            } catch (Exception e) {
                // continue
            }
        }
        
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "批量审核完成");
        result.put("successCount", successCount);
        result.put("totalCount", videoIds.size());
        
        return ResponseEntity.ok(result);
    }

    /**
     * 获取审核统计
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getAuditStats() {

        long pendingCount = videoAuditRepository.countByAuditStatus(VideoAudit.STATUS_PENDING);
        long approvedCount = videoAuditRepository.countByAuditStatus(VideoAudit.STATUS_APPROVED);
        long rejectedCount = videoAuditRepository.countByAuditStatus(VideoAudit.STATUS_REJECTED);

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        Map<String, Long> stats = new HashMap<>();
        stats.put("pending", pendingCount);
        stats.put("approved", approvedCount);
        stats.put("rejected", rejectedCount);
        stats.put("total", pendingCount + approvedCount + rejectedCount);
        result.put("data", stats);

        return ResponseEntity.ok(result);
    }

    /**
     * 更新视频信息（标题、描述等）
     */
    @PutMapping("/video/{videoId}")
    public ResponseEntity<Map<String, Object>> updateVideoInfo(
            @PathVariable Long videoId,
            @RequestBody UpdateVideoInfoRequest request) {

        Videos video = videosRepository.findById(videoId).orElse(null);
        if (video == null) {
            Map<String, Object> error = new HashMap<>();
            error.put("code", 404);
            error.put("message", "视频不存在");
            return ResponseEntity.status(404).body(error);
        }

        // 更新标题
        if (request.getTitle() != null) {
            video.setTitle(request.getTitle());
        }

        // 更新描述
        if (request.getDescription() != null) {
            video.setDescription(request.getDescription());
        }

        video.setUpdatedAt(LocalDateTime.now());
        Videos savedVideo = videosRepository.save(video);

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "视频信息更新成功");
        result.put("data", convertVideoToMap(savedVideo));

        return ResponseEntity.ok(result);
    }

    /**
     * 转换视频实体为Map
     */
    private Map<String, Object> convertVideoToMap(Videos video) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", video.getId());
        map.put("userId", video.getUserId());
        map.put("title", video.getTitle());
        map.put("description", video.getDescription());
        map.put("cover", video.getCover());
        map.put("videoUrl", video.getVideoUrl());
        map.put("duration", video.getDuration());
        map.put("status", video.getStatus());
        map.put("viewCount", video.getViewCount());
        map.put("likeCount", video.getLikeCount());
        map.put("commentCount", video.getCommentCount());
        map.put("shareCount", video.getShareCount());
        map.put("createdAt", video.getCreatedAt());
        map.put("updatedAt", video.getUpdatedAt());
        return map;
    }

    /**
     * 更新视频信息请求体
     */
    public static class UpdateVideoInfoRequest {
        private String title;
        private String description;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
    }
}
