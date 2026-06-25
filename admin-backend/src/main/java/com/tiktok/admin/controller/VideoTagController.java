package com.tiktok.admin.controller;

import com.tiktok.admin.entity.VideoTag;
import com.tiktok.admin.service.VideoTagService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 视频标签管理控制器
 */
@RestController
@RequestMapping("/api/admin/video-tags")
@CrossOrigin(origins = "*", allowedHeaders = "*", methods = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE, RequestMethod.OPTIONS}, allowCredentials = "false")
public class VideoTagController {

    @Autowired
    private VideoTagService videoTagService;

    /**
     * 测试接口
     */
    @GetMapping("/test")
    public ResponseEntity<Map<String, Object>> test() {
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "Video tags API is working");
        return ResponseEntity.ok(result);
    }

    /**
     * 分页查询视频标签列表
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getVideoTags(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword) {

        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<VideoTag> videoTagPage;

        if (keyword != null && !keyword.isEmpty()) {
            videoTagPage = videoTagService.searchVideoTags(keyword, pageRequest);
        } else if (category != null && !category.isEmpty()) {
            videoTagPage = videoTagService.getVideoTagsByCategory(category, pageRequest);
        } else {
            videoTagPage = videoTagService.getVideoTags(pageRequest);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("data", videoTagPage.getContent());
        result.put("total", videoTagPage.getTotalElements());
        result.put("page", page);
        result.put("size", size);
        result.put("totalPages", videoTagPage.getTotalPages());

        return ResponseEntity.ok(result);
    }

    /**
     * 获取所有视频标签（供App调用）
     */
    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAllEnabledVideoTags() {
        List<VideoTag> tags = videoTagService.getAllEnabledVideoTags();

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("data", tags);

        return ResponseEntity.ok(result);
    }

    /**
     * 获取热门标签（供App调用）
     */
    @GetMapping("/hot")
    public ResponseEntity<Map<String, Object>> getHotVideoTags(
            @RequestParam(defaultValue = "1") Integer minHotLevel) {
        List<VideoTag> tags = videoTagService.getHotVideoTags(minHotLevel);

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("data", tags);

        return ResponseEntity.ok(result);
    }

    /**
     * 根据ID获取视频标签
     */
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getVideoTagById(@PathVariable Long id) {
        return videoTagService.getVideoTagById(id)
                .map(tag -> {
                    Map<String, Object> result = new HashMap<>();
                    result.put("code", 200);
                    result.put("message", "success");
                    result.put("data", tag);
                    return ResponseEntity.ok(result);
                })
                .orElseGet(() -> {
                    Map<String, Object> result = new HashMap<>();
                    result.put("code", 404);
                    result.put("message", "标签不存在");
                    return ResponseEntity.status(404).body(result);
                });
    }

    /**
     * 创建视频标签
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> createVideoTag(@RequestBody Map<String, Object> request) {
        try {
            String tagName = (String) request.get("tagName");
            String tagCategory = (String) request.get("tagCategory");
            Integer hotLevel = request.get("hotLevel") != null ? (Integer) request.get("hotLevel") : 0;

            if (tagName == null || tagName.trim().isEmpty()) {
                Map<String, Object> result = new HashMap<>();
                result.put("code", 400);
                result.put("message", "标签名称不能为空");
                return ResponseEntity.badRequest().body(result);
            }

            VideoTag created = videoTagService.createVideoTag(tagName.trim(), tagCategory, hotLevel);

            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "创建成功");
            result.put("data", created);

            return ResponseEntity.ok(result);
        } catch (RuntimeException e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 400);
            result.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(result);
        }
    }

    /**
     * 更新视频标签
     */
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> updateVideoTag(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request) {
        try {
            String tagName = (String) request.get("tagName");
            String tagCategory = (String) request.get("tagCategory");
            Integer hotLevel = (Integer) request.get("hotLevel");

            VideoTag updated = videoTagService.updateVideoTag(id, tagName, tagCategory, hotLevel);

            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "更新成功");
            result.put("data", updated);

            return ResponseEntity.ok(result);
        } catch (RuntimeException e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 400);
            result.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(result);
        }
    }

    /**
     * 删除视频标签
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> deleteVideoTag(@PathVariable Long id) {
        try {
            videoTagService.deleteVideoTag(id);

            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "删除成功");

            return ResponseEntity.ok(result);
        } catch (RuntimeException e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 400);
            result.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(result);
        }
    }

    /**
     * 批量删除视频标签
     */
    @DeleteMapping("/batch")
    public ResponseEntity<Map<String, Object>> deleteVideoTags(@RequestBody List<Long> ids) {
        try {
            videoTagService.deleteVideoTags(ids);

            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "批量删除成功");

            return ResponseEntity.ok(result);
        } catch (RuntimeException e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 400);
            result.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(result);
        }
    }

    /**
     * 批量减少标签使用次数（供App调用）
     * 当App端删除已通过审批的视频时调用
     */
    @PostMapping("/decrement-usage")
    public ResponseEntity<Map<String, Object>> decrementUsageCount(@RequestBody List<String> tagNames) {
        try {
            videoTagService.decrementUsageCountByNames(tagNames);

            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "标签使用次数已减少");

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 500);
            result.put("message", e.getMessage());
            return ResponseEntity.status(500).body(result);
        }
    }
}
