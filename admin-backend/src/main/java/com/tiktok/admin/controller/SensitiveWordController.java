package com.tiktok.admin.controller;

import com.tiktok.admin.entity.SensitiveWord;
import com.tiktok.admin.service.SensitiveWordService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 敏感词管理控制器
 */
@RestController
@RequestMapping("/api/admin/sensitive-words")
@CrossOrigin(origins = "*", allowedHeaders = "*", methods = {RequestMethod.GET, RequestMethod.POST, RequestMethod.PUT, RequestMethod.DELETE, RequestMethod.OPTIONS}, allowCredentials = "false")
public class SensitiveWordController {

    @Autowired
    private SensitiveWordService sensitiveWordService;

    /**
     * 测试接口
     */
    @GetMapping("/test")
    public ResponseEntity<Map<String, Object>> test() {
        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "Sensitive words API is working");
        return ResponseEntity.ok(result);
    }

    /**
     * 分页查询敏感词列表
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getSensitiveWords(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword) {

        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<SensitiveWord> sensitiveWordPage;

        if (status != null) {
            sensitiveWordPage = sensitiveWordService.getSensitiveWordsByStatus(status, pageRequest);
        } else {
            sensitiveWordPage = sensitiveWordService.getSensitiveWords(pageRequest);
        }

        // 如果有关键词，进行过滤
        List<SensitiveWord> filteredContent = sensitiveWordPage.getContent();
        if (keyword != null && !keyword.isEmpty()) {
            final String searchKeyword = keyword.toLowerCase();
            filteredContent = filteredContent.stream()
                    .filter(sw -> sw.getWord().toLowerCase().contains(searchKeyword) ||
                            (sw.getCategory() != null && sw.getCategory().toLowerCase().contains(searchKeyword)))
                    .toList();
        }

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("data", filteredContent);
        result.put("total", sensitiveWordPage.getTotalElements());
        result.put("page", page);
        result.put("size", size);
        result.put("totalPages", sensitiveWordPage.getTotalPages());

        return ResponseEntity.ok(result);
    }

    /**
     * 获取所有启用的敏感词（供App调用）
     */
    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAllEnabledSensitiveWords() {
        List<SensitiveWord> words = sensitiveWordService.getAllEnabledSensitiveWords();

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", "success");
        result.put("data", words);

        return ResponseEntity.ok(result);
    }

    /**
     * 根据ID获取敏感词
     */
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getSensitiveWordById(@PathVariable Long id) {
        return sensitiveWordService.getSensitiveWordById(id)
                .map(sw -> {
                    Map<String, Object> result = new HashMap<>();
                    result.put("code", 200);
                    result.put("message", "success");
                    result.put("data", sw);
                    return ResponseEntity.ok(result);
                })
                .orElseGet(() -> {
                    Map<String, Object> result = new HashMap<>();
                    result.put("code", 404);
                    result.put("message", "敏感词不存在");
                    return ResponseEntity.status(404).body(result);
                });
    }

    /**
     * 创建敏感词
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> createSensitiveWord(@RequestBody Map<String, Object> request) {
        try {
            String word = (String) request.get("word");
            String category = (String) request.get("category");
            Integer status = request.get("status") != null ? (Integer) request.get("status") : SensitiveWord.STATUS_ENABLED;

            if (word == null || word.trim().isEmpty()) {
                Map<String, Object> result = new HashMap<>();
                result.put("code", 400);
                result.put("message", "敏感词不能为空");
                return ResponseEntity.badRequest().body(result);
            }

            SensitiveWord created = sensitiveWordService.createSensitiveWord(word.trim(), category, status);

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
     * 更新敏感词
     */
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> updateSensitiveWord(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request) {
        try {
            String word = (String) request.get("word");
            String category = (String) request.get("category");
            Integer status = (Integer) request.get("status");

            SensitiveWord updated = sensitiveWordService.updateSensitiveWord(id, word, category, status);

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
     * 删除敏感词
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> deleteSensitiveWord(@PathVariable Long id) {
        try {
            sensitiveWordService.deleteSensitiveWord(id);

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
     * 批量删除敏感词
     */
    @DeleteMapping("/batch")
    public ResponseEntity<Map<String, Object>> deleteSensitiveWords(@RequestBody List<Long> ids) {
        try {
            sensitiveWordService.deleteSensitiveWords(ids);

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
     * 检查文本是否包含敏感词
     */
    @PostMapping("/check")
    public ResponseEntity<Map<String, Object>> checkSensitiveWords(@RequestBody Map<String, String> request) {
        String text = request.get("text");

        if (text == null || text.isEmpty()) {
            Map<String, Object> result = new HashMap<>();
            result.put("code", 200);
            result.put("message", "success");
            result.put("hasSensitiveWord", false);
            result.put("sensitiveWords", new ArrayList<>());
            return ResponseEntity.ok(result);
        }

        List<String> sensitiveWords = sensitiveWordService.checkAllSensitiveWords(text);
        boolean hasSensitiveWord = !sensitiveWords.isEmpty();

        Map<String, Object> result = new HashMap<>();
        result.put("code", 200);
        result.put("message", hasSensitiveWord ? "包含敏感词" : "success");
        result.put("hasSensitiveWord", hasSensitiveWord);
        result.put("sensitiveWords", sensitiveWords);

        return ResponseEntity.ok(result);
    }
}
