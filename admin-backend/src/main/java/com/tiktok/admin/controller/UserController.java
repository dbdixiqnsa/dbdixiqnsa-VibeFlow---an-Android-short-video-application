package com.tiktok.admin.controller;

import com.tiktok.admin.entity.Users;
import com.tiktok.admin.repository.UsersRepository;
import com.tiktok.admin.repository.UserRateLimitRepository;
import com.tiktok.admin.service.OssService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户管理控制器（用于限流管理等）
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/app-users")
@RequiredArgsConstructor
public class UserController {

    private final UsersRepository usersRepository;
    private final UserRateLimitRepository userRateLimitRepository;
    private final OssService ossService;

    /**
     * 获取用户列表（关联限流信息）
     */
    @GetMapping
    public ResponseEntity<?> getUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String rateLimitStatus,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {

        Sort sort = Sort.by(sortBy);
        if ("desc".equalsIgnoreCase(sortDir)) {
            sort = sort.descending();
        } else {
            sort = sort.ascending();
        }

        Pageable pageable = PageRequest.of(page, size, sort);

        // 根据筛选条件查询
        Page<Users> usersPage;
        if (keyword != null || status != null || rateLimitStatus != null) {
            Specification<Users> spec = (root, query, cb) -> {
                List<Predicate> predicates = new java.util.ArrayList<>();
                if (keyword != null && !keyword.isEmpty()) {
                    String pattern = "%" + keyword + "%";
                    predicates.add(cb.or(
                        cb.like(root.get("username"), pattern),
                        cb.like(root.get("nickname"), pattern)
                    ));
                }
                if (status != null) {
                    predicates.add(cb.equal(root.get("status"), status));
                }
                // 限流状态筛选需要在关联查询后处理，这里暂时忽略
                return cb.and(predicates.toArray(new Predicate[0]));
            };
            usersPage = usersRepository.findAll(spec, pageable);
        } else {
            usersPage = usersRepository.findAll(pageable);
        }

        // 获取所有有限流配置的用户ID
        List<Object[]> rateLimitRows = userRateLimitRepository.findAllRateLimitUserIds();
        Map<Long, Map<String, Object>> rateLimitMap = new HashMap<>();
        for (Object[] row : rateLimitRows) {
            Long userId = ((Number) row[0]).longValue();
            Map<String, Object> rateLimitInfo = new HashMap<>();
            rateLimitInfo.put("rateLimitLevel", row[1]);
            rateLimitInfo.put("isActive", row[2]);
            rateLimitInfo.put("reason", row[3]);
            rateLimitMap.put(userId, rateLimitInfo);
        }

        // 转换用户列表，添加限流信息
        List<Map<String, Object>> userList = usersPage.getContent().stream().map(user -> {
            Map<String, Object> userMap = new HashMap<>();
            userMap.put("id", user.getId());
            userMap.put("username", user.getUsername());
            userMap.put("nickname", user.getNickname());
            userMap.put("avatar", user.getAvatar());
            userMap.put("backgroundCover", user.getBackgroundCover());
            userMap.put("signature", user.getSignature());
            userMap.put("email", user.getEmail());
            userMap.put("phone", user.getPhone());
            userMap.put("gender", user.getGender());
            userMap.put("birthday", user.getBirthday());
            userMap.put("showBirthday", user.getShowBirthday());
            userMap.put("location", user.getLocation());
            userMap.put("status", user.getStatus());
            userMap.put("followCount", user.getFollowCount());
            userMap.put("followerCount", user.getFollowerCount());
            userMap.put("videoCount", user.getVideoCount());
            userMap.put("likeCount", user.getLikeCount());
            userMap.put("createdAt", user.getCreatedAt());

            // 添加限流信息
            Map<String, Object> rateLimitInfo = rateLimitMap.get(user.getId());
            if (rateLimitInfo != null) {
                userMap.put("hasRateLimit", true);
                userMap.put("rateLimitLevel", rateLimitInfo.get("rateLimitLevel"));
                userMap.put("rateLimitActive", rateLimitInfo.get("isActive"));
                userMap.put("rateLimitReason", rateLimitInfo.get("reason"));
            } else {
                userMap.put("hasRateLimit", false);
                userMap.put("rateLimitLevel", 1.0);
                userMap.put("rateLimitActive", 0);
                userMap.put("rateLimitReason", null);
            }

            return userMap;
        }).toList();

        // 根据限流状态筛选
        if (rateLimitStatus != null && !rateLimitStatus.isEmpty()) {
            final String filterStatus = rateLimitStatus;
            userList = userList.stream()
                .filter(user -> {
                    Object isActiveObj = user.get("rateLimitActive");
                    boolean isActive = isActiveObj != null && (Integer) isActiveObj == 1;
                    if ("limited".equals(filterStatus)) {
                        return isActive;
                    } else if ("normal".equals(filterStatus)) {
                        return !isActive;
                    }
                    return true;
                })
                .toList();
        }

        Map<String, Object> response = Map.of(
            "content", userList,
            "totalElements", userList.size(),
            "totalPages", (int) Math.ceil((double) userList.size() / size),
            "currentPage", page,
            "size", size
        );

        return ResponseEntity.ok(response);
    }

    /**
     * 获取用户详情
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getUser(@PathVariable Long id) {
        return usersRepository.findById(id)
                .map(user -> {
                    Map<String, Object> userMap = new HashMap<>();
                    userMap.put("id", user.getId());
                    userMap.put("username", user.getUsername());
                    userMap.put("nickname", user.getNickname());
                    userMap.put("avatar", user.getAvatar());
                    userMap.put("email", user.getEmail());
                    userMap.put("phone", user.getPhone());
                    userMap.put("gender", user.getGender());
                    userMap.put("birthday", user.getBirthday());
                    userMap.put("signature", user.getSignature());
                    userMap.put("location", user.getLocation());
                    userMap.put("followCount", user.getFollowCount());
                    userMap.put("followerCount", user.getFollowerCount());
                    userMap.put("videoCount", user.getVideoCount());
                    userMap.put("likeCount", user.getLikeCount());
                    userMap.put("favoriteCount", user.getFavoriteCount());
                    userMap.put("status", user.getStatus());
                    userMap.put("createdAt", user.getCreatedAt());
                    userMap.put("updatedAt", user.getUpdatedAt());

                    // 查询限流信息
                    userRateLimitRepository.findByUserId(id).ifPresent(rateLimit -> {
                        userMap.put("hasRateLimit", true);
                        userMap.put("rateLimitLevel", rateLimit.getRateLimitLevel());
                        userMap.put("rateLimitActive", rateLimit.getIsActive());
                        userMap.put("rateLimitReason", rateLimit.getReason());
                        userMap.put("rateLimitStartedAt", rateLimit.getStartedAt());
                        userMap.put("rateLimitEndedAt", rateLimit.getEndedAt());
                    });

                    return ResponseEntity.ok(userMap);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * 搜索用户（按用户名或昵称）
     */
    @GetMapping("/search")
    public ResponseEntity<?> searchUsers(@RequestParam String keyword) {
        List<Users> users = usersRepository.findTop20ByUsernameContainingOrNicknameContaining(keyword, keyword);
        List<Map<String, Object>> userList = users.stream().map(user -> {
            Map<String, Object> userMap = new HashMap<>();
            userMap.put("id", user.getId());
            userMap.put("username", user.getUsername());
            userMap.put("nickname", user.getNickname());
            userMap.put("avatar", user.getAvatar());
            return userMap;
        }).toList();
        return ResponseEntity.ok(userList);
    }

    /**
     * 封禁/解禁用户
     * @param id 用户ID
     * @param operatorId 操作人ID
     * @param action ban=封禁，unban=解禁
     */
    @PostMapping("/{id}/status")
    public ResponseEntity<?> updateUserStatus(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") Long operatorId,
            @RequestParam String action) {
        return usersRepository.findById(id)
                .map(user -> {
                    if ("ban".equalsIgnoreCase(action)) {
                        user.setStatus(0); // 封禁
                        log.info("封禁用户，用户ID: {}, 操作人ID: {}", id, operatorId);
                    } else if ("unban".equalsIgnoreCase(action)) {
                        user.setStatus(1); // 解禁
                        log.info("解禁用户，用户ID: {}, 操作人ID: {}", id, operatorId);
                    } else {
                        return ResponseEntity.badRequest().body(Map.of("code", 400, "message", "无效的操作类型"));
                    }
                    usersRepository.save(user);
                    return ResponseEntity.ok(Map.of("code", 200, "message", "操作成功"));
                })
                .orElse(ResponseEntity.status(404).body(Map.of("code", 404, "message", "用户不存在")));
    }

    /**
     * 更新用户信息（管理员编辑）
     * @param id 用户ID
     * @param request 更新请求
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> updateUser(
            @PathVariable Long id,
            @RequestBody UpdateUserRequest request) {
        return usersRepository.findById(id)
                .map(user -> {
                    // 如果更新了头像，先删除旧的OSS文件
                    if (request.getAvatar() != null && !request.getAvatar().isEmpty()) {
                        String oldAvatar = user.getAvatar();
                        // 删除旧的OSS头像文件
                        if (oldAvatar != null && !oldAvatar.isEmpty() && ossService.isOssFile(oldAvatar)) {
                            boolean deleted = ossService.deleteFile(oldAvatar);
                            log.info("删除旧头像: {}, 结果: {}", oldAvatar, deleted);
                        }
                        user.setAvatar(request.getAvatar());
                    }

                    // 更新可编辑字段
                    if (request.getNickname() != null) {
                        user.setNickname(request.getNickname());
                    }
                    if (request.getSignature() != null) {
                        user.setSignature(request.getSignature());
                    }
                    if (request.getGender() != null) {
                        user.setGender(request.getGender());
                    }
                    if (request.getBirthday() != null) {
                        user.setBirthday(request.getBirthday());
                    }
                    if (request.getLocation() != null) {
                        user.setLocation(request.getLocation());
                    }
                    if (request.getShowBirthday() != null) {
                        user.setShowBirthday(request.getShowBirthday());
                    }
                    if (request.getBackgroundCover() != null) {
                        // 如果更新了背景封面，先删除旧的OSS文件
                        String oldBgCover = user.getBackgroundCover();
                        if (oldBgCover != null && !oldBgCover.isEmpty() && ossService.isOssFile(oldBgCover)) {
                            boolean deleted = ossService.deleteFile(oldBgCover);
                            log.info("删除旧背景封面: {}, 结果: {}", oldBgCover, deleted);
                        }
                        user.setBackgroundCover(request.getBackgroundCover());
                    }

                    user.setUpdatedAt(LocalDateTime.now());
                    usersRepository.save(user);

                    log.info("管理员更新用户信息，用户ID: {}", id);

                    Map<String, Object> userMap = new HashMap<>();
                    userMap.put("id", user.getId());
                    userMap.put("username", user.getUsername());
                    userMap.put("nickname", user.getNickname());
                    userMap.put("avatar", user.getAvatar());
                    userMap.put("email", user.getEmail());
                    userMap.put("phone", user.getPhone());
                    userMap.put("gender", user.getGender());
                    userMap.put("birthday", user.getBirthday());
                    userMap.put("signature", user.getSignature());
                    userMap.put("location", user.getLocation());
                    userMap.put("status", user.getStatus());
                    userMap.put("updatedAt", user.getUpdatedAt());

                    return ResponseEntity.ok(Map.of("code", 200, "message", "更新成功", "data", userMap));
                })
                .orElse(ResponseEntity.status(404).body(Map.of("code", 404, "message", "用户不存在")));
    }

    /**
     * 上传用户头像（文件上传方式）
     */
    @PostMapping("/{id}/avatar/upload")
    public ResponseEntity<?> uploadAvatar(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {
        // 验证文件
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("code", 400, "message", "请选择要上传的头像文件"));
        }

        // 验证文件类型
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return ResponseEntity.badRequest().body(Map.of("code", 400, "message", "只能上传图片文件"));
        }

        // 验证文件大小（最大5MB）
        if (file.getSize() > 5 * 1024 * 1024) {
            return ResponseEntity.badRequest().body(Map.of("code", 400, "message", "头像文件大小不能超过5MB"));
        }

        return usersRepository.findById(id)
                .map(user -> {
                    // 上传文件到OSS
                    String avatarUrl = ossService.uploadFile(file, "avatars");
                    if (avatarUrl == null) {
                        return ResponseEntity.internalServerError().body(Map.of("code", 500, "message", "头像上传失败"));
                    }

                    // 先删除旧的OSS头像文件
                    String oldAvatar = user.getAvatar();
                    if (oldAvatar != null && !oldAvatar.isEmpty() && ossService.isOssFile(oldAvatar)) {
                        boolean deleted = ossService.deleteFile(oldAvatar);
                        log.info("删除旧头像: {}, 结果: {}", oldAvatar, deleted);
                    }

                    // 更新用户头像
                    user.setAvatar(avatarUrl);
                    user.setUpdatedAt(LocalDateTime.now());
                    usersRepository.save(user);

                    log.info("用户 {} 头像更新成功: {}", id, avatarUrl);
                    return ResponseEntity.ok(Map.of("code", 200, "message", "头像上传成功", "avatar", avatarUrl));
                })
                .orElse(ResponseEntity.status(404).body(Map.of("code", 404, "message", "用户不存在")));
    }

    /**
     * 上传用户背景封面（文件上传方式）
     */
    @PostMapping("/{id}/background/upload")
    public ResponseEntity<?> uploadBackground(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {
        // 验证文件
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("code", 400, "message", "请选择要上传的背景图片"));
        }

        // 验证文件类型
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return ResponseEntity.badRequest().body(Map.of("code", 400, "message", "只能上传图片文件"));
        }

        // 验证文件大小（最大10MB）
        if (file.getSize() > 10 * 1024 * 1024) {
            return ResponseEntity.badRequest().body(Map.of("code", 400, "message", "背景图片大小不能超过10MB"));
        }

        return usersRepository.findById(id)
                .map(user -> {
                    // 上传文件到OSS
                    String backgroundUrl = ossService.uploadFile(file, "backgrounds");
                    if (backgroundUrl == null) {
                        return ResponseEntity.internalServerError().body(Map.of("code", 500, "message", "背景封面上传失败"));
                    }

                    // 先删除旧的OSS背景封面
                    String oldBackground = user.getBackgroundCover();
                    if (oldBackground != null && !oldBackground.isEmpty() && ossService.isOssFile(oldBackground)) {
                        boolean deleted = ossService.deleteFile(oldBackground);
                        log.info("删除旧背景封面: {}, 结果: {}", oldBackground, deleted);
                    }

                    // 更新用户背景封面
                    user.setBackgroundCover(backgroundUrl);
                    user.setUpdatedAt(LocalDateTime.now());
                    usersRepository.save(user);

                    log.info("用户 {} 背景封面上传成功: {}", id, backgroundUrl);
                    return ResponseEntity.ok(Map.of("code", 200, "message", "背景封面上传成功", "backgroundCover", backgroundUrl));
                })
                .orElse(ResponseEntity.status(404).body(Map.of("code", 404, "message", "用户不存在")));
    }

    /**
     * 更新用户信息的请求体
     */
    @lombok.Data
    public static class UpdateUserRequest {
        private String nickname;
        private String avatar;
        private String signature;
        private Integer gender;
        private LocalDate birthday;
        private String location;
        private Integer showBirthday;
        private String backgroundCover;
    }
}
