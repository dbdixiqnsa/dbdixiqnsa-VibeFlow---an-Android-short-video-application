package com.tiktok.admin.service.impl;

import com.tiktok.admin.entity.Reports;
import com.tiktok.admin.entity.Users;
import com.tiktok.admin.entity.Videos;
import com.tiktok.admin.repository.ReportsRepository;
import com.tiktok.admin.repository.UsersRepository;
import com.tiktok.admin.repository.VideoElasticsearchRepository;
import com.tiktok.admin.repository.VideosRepository;
import com.tiktok.admin.service.ReportsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.*;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 举报管理服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportsServiceImpl implements ReportsService {

    private final ReportsRepository reportsRepository;
    private final VideosRepository videosRepository;
    private final UsersRepository usersRepository;
    private final VideoElasticsearchRepository videoElasticsearchRepository;

    @Override
    public Page<Map<String, Object>> getReportsPage(Pageable pageable, Integer type, Integer status, Integer reason, String keyword) {
        Specification<Reports> spec = buildSpecification(type, status, reason, keyword);
        Page<Reports> reportsPage = reportsRepository.findAll(spec, pageable);

        List<Map<String, Object>> content = reportsPage.getContent().stream()
            .map(this::convertToMapWithTarget)
            .collect(ArrayList::new, (list, item) -> list.add(item), ArrayList::addAll);

        return new PageImpl<>(content, pageable, reportsPage.getTotalElements());
    }

    @Override
    public Map<String, Object> getReportDetail(Long id) {
        log.info("开始获取举报详情，举报ID: {}", id);
        Reports report = reportsRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("举报不存在"));

        Map<String, Object> result = convertToMap(report);

        // 获取举报人信息
        if (report.getReporterId() != null) {
            Users reporter = usersRepository.findById(report.getReporterId()).orElse(null);
            if (reporter != null) {
                Map<String, Object> reporterInfo = new HashMap<>();
                reporterInfo.put("id", reporter.getId());
                reporterInfo.put("username", reporter.getUsername());
                reporterInfo.put("nickname", reporter.getNickname());
                reporterInfo.put("avatar", reporter.getAvatar());
                result.put("reporter", reporterInfo);
            }
        }

        // 获取被举报对象信息
        if (report.getType() != null && report.getTargetId() != null) {
            Map<String, Object> targetInfo = getTargetInfo(report.getType(), report.getTargetId());
            result.put("target", targetInfo);
        }

        return result;
    }

    @Override
    @Transactional
    public Map<String, Object> handleReport(Long id, Integer status, String handleResult, Integer penalty, Long operatorId) {
        log.info("处理举报，举报ID: {}, 处理状态: {}, 处罚措施: {}", id, status, penalty);

        Reports report = reportsRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("举报不存在"));

        if (report.getStatus() != 0) {
            throw new RuntimeException("该举报已处理，不能重复处理");
        }

        // 更新举报处理状态
        report.setStatus(status);
        report.setHandlerId(operatorId);
        report.setHandleResult(handleResult);
        report.setPenalty(penalty);
        report.setUpdatedAt(LocalDateTime.now());

        Reports savedReport = reportsRepository.save(report);

        // 如果处罚措施是封禁，且被举报对象是用户或视频（需要封禁视频发布者）
        if (penalty != null && penalty == 3 && report.getType() != null) {
            Long userIdToBan = getUserIdFromReport(report);
            if (userIdToBan != null) {
                banUser(userIdToBan, operatorId);
            }
        }

        // 如果处罚措施是下架（4），且被举报对象是视频，将视频状态改为5
        if (penalty != null && penalty == 4 && report.getType() != null && report.getType() == 1) {
            Long videoId = report.getTargetId();
            if (videoId != null) {
                Videos video = videosRepository.findById(videoId)
                    .orElseThrow(() -> new RuntimeException("视频不存在"));
                video.setStatus(5);
                video.setUpdatedAt(LocalDateTime.now());
                videosRepository.save(video);
                log.info("视频已下架，视频ID: {}, 新状态: 5", videoId);

                // 同步删除 ES 中的视频索引
                try {
                    boolean esDeleted = videoElasticsearchRepository.deleteVideo(videoId);
                    if (esDeleted) {
                        log.info("ES视频索引同步删除成功，视频ID: {}", videoId);
                    }
                } catch (Exception e) {
                    log.error("ES视频索引删除失败，视频ID: {}, error: {}", videoId, e.getMessage(), e);
                }
            }
        }

        log.info("举报处理完成，举报ID: {}", id);
        return convertToMap(savedReport);
    }

    @Override
    @Transactional
    public Map<String, Object> offlineVideo(Long videoId, Long operatorId) {
        log.info("下架视频，视频ID: {}, 操作人ID: {}", videoId, operatorId);

        Videos video = videosRepository.findById(videoId)
            .orElseThrow(() -> new RuntimeException("视频不存在"));

        // 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除，5-已下架
        // 下架视频：将状态改为5（已下架，可恢复上架）
        video.setStatus(5);
        video.setUpdatedAt(LocalDateTime.now());

        Videos savedVideo = videosRepository.save(video);

        // 同步删除 ES 中的视频索引
        try {
            boolean esDeleted = videoElasticsearchRepository.deleteVideo(videoId);
            if (esDeleted) {
                log.info("ES视频索引同步删除成功，视频ID: {}", videoId);
            } else {
                log.warn("ES视频索引删除返回false，视频ID: {}", videoId);
            }
        } catch (Exception e) {
            log.error("ES视频索引删除失败，视频ID: {}, error: {}", videoId, e.getMessage(), e);
            // ES删除失败不影响主业务，记录日志即可
        }

        log.info("视频下架完成，视频ID: {}, 新状态: 5", videoId);
        return convertVideoToMap(savedVideo);
    }

    @Override
    @Transactional
    public Map<String, Object> deleteVideo(Long videoId, Long operatorId) {
        log.info("删除视频，视频ID: {}, 操作人ID: {}", videoId, operatorId);

        Videos video = videosRepository.findById(videoId)
            .orElseThrow(() -> new RuntimeException("视频不存在"));

        // 物理删除视频
        videosRepository.delete(video);

        log.info("视频删除完成，视频ID: {}", videoId);
        return Map.of("message", "视频删除成功", "videoId", videoId);
    }

    @Override
    @Transactional
    public Map<String, Object> updateVideo(Long videoId, String title, String description, Long operatorId) {
        log.info("编辑视频信息，视频ID: {}, 新标题: {}", videoId, title);

        Videos video = videosRepository.findById(videoId)
            .orElseThrow(() -> new RuntimeException("视频不存在"));

        if (title != null) {
            video.setTitle(title);
        }
        if (description != null) {
            video.setDescription(description);
        }
        video.setUpdatedAt(LocalDateTime.now());

        Videos savedVideo = videosRepository.save(video);

        log.info("视频信息编辑完成，视频ID: {}", videoId);
        return convertVideoToMap(savedVideo);
    }

    @Override
    @Transactional
    public Map<String, Object> banUser(Long userId, Long operatorId) {
        log.info("封禁用户，用户ID: {}, 操作人ID: {}", userId, operatorId);

        Users user = usersRepository.findById(userId)
            .orElseThrow(() -> new RuntimeException("用户不存在"));

        if (user.getStatus() == 0) {
            throw new RuntimeException("该用户已被封禁");
        }

        // 设置用户状态为已禁用（0表示已禁用）
        user.setStatus(0);
        user.setUpdatedAt(LocalDateTime.now());

        Users savedUser = usersRepository.save(user);

        log.info("用户封禁完成，用户ID: {}", userId);
        return Map.of("message", "用户封禁成功", "userId", userId);
    }

    @Override
    @Transactional
    public Map<String, Object> unbanUser(Long userId, Long operatorId) {
        log.info("恢复用户，用户ID: {}, 操作人ID: {}", userId, operatorId);

        Users user = usersRepository.findById(userId)
            .orElseThrow(() -> new RuntimeException("用户不存在"));

        if (user.getStatus() != 0) {
            throw new RuntimeException("该用户未被封禁");
        }

        // 恢复用户状态为正常（1表示正常）
        user.setStatus(1);
        user.setUpdatedAt(LocalDateTime.now());

        Users savedUser = usersRepository.save(user);

        log.info("用户恢复完成，用户ID: {}", userId);
        return Map.of("message", "用户恢复成功", "userId", userId);
    }

    @Override
    @Transactional
    public Map<String, Object> restoreVideo(Long videoId, Long operatorId) {
        log.info("恢复视频上架，视频ID: {}, 操作人ID: {}", videoId, operatorId);

        Videos video = videosRepository.findById(videoId)
            .orElseThrow(() -> new RuntimeException("视频不存在"));

        // 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除，5-已下架
        // 恢复视频状态为已完成（2表示已完成/已上架）
        if (video.getStatus() != 5) {
            throw new RuntimeException("该视频未下架");
        }
        video.setStatus(2);
        video.setUpdatedAt(LocalDateTime.now());

        Videos savedVideo = videosRepository.save(video);

        log.info("视频恢复上架完成，视频ID: {}", videoId);
        return convertVideoToMap(savedVideo);
    }

    @Override
    public Map<String, Object> getVideoDetail(Long videoId) {
        log.info("获取视频详情，视频ID: {}", videoId);

        Videos video = videosRepository.findById(videoId)
            .orElseThrow(() -> new RuntimeException("视频不存在"));

        Map<String, Object> result = convertVideoToMap(video);

        // 获取发布者信息
        if (video.getUserId() != null) {
            Users user = usersRepository.findById(video.getUserId()).orElse(null);
            if (user != null) {
                Map<String, Object> userInfo = new HashMap<>();
                userInfo.put("id", user.getId());
                userInfo.put("username", user.getUsername());
                userInfo.put("nickname", user.getNickname());
                userInfo.put("avatar", user.getAvatar());
                userInfo.put("status", user.getStatus());
                result.put("user", userInfo);
            }
        }

        return result;
    }

    /**
     * 构建查询规格
     */
    private Specification<Reports> buildSpecification(Integer type, Integer status, Integer reason, String keyword) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            if (reason != null) {
                predicates.add(cb.equal(root.get("reason"), reason));
            }

            if (keyword != null && !keyword.trim().isEmpty()) {
                // 可以扩展搜索逻辑，比如搜索描述
                predicates.add(cb.like(root.get("description"), "%" + keyword + "%"));
            }

            query.orderBy(cb.desc(root.get("createdAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 转换举报实体为Map
     */
    private Map<String, Object> convertToMap(Reports report) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", report.getId());
        map.put("reporterId", report.getReporterId());
        map.put("type", report.getType());
        map.put("typeName", getTypeName(report.getType()));
        map.put("targetId", report.getTargetId());
        map.put("reason", report.getReason());
        map.put("reasonName", getReasonName(report.getReason()));
        map.put("description", report.getDescription());
        map.put("status", report.getStatus());
        map.put("statusName", getStatusName(report.getStatus()));
        map.put("handlerId", report.getHandlerId());
        map.put("handleResult", report.getHandleResult());
        map.put("penalty", report.getPenalty());
        map.put("penaltyName", getPenaltyName(report.getPenalty()));
        map.put("createdAt", report.getCreatedAt());
        map.put("updatedAt", report.getUpdatedAt());
        return map;
    }

    /**
     * 转换举报实体为Map（包含目标信息）
     */
    private Map<String, Object> convertToMapWithTarget(Reports report) {
        Map<String, Object> map = convertToMap(report);

        // 添加目标信息用于前端展示封面
        if (report.getType() != null && report.getTargetId() != null) {
            Map<String, Object> targetInfo = getTargetInfo(report.getType(), report.getTargetId());
            map.put("target", targetInfo);
        }

        return map;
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
        map.put("statusName", getVideoStatusName(video.getStatus()));
        map.put("viewCount", video.getViewCount());
        map.put("likeCount", video.getLikeCount());
        map.put("commentCount", video.getCommentCount());
        map.put("createdAt", video.getCreatedAt());
        map.put("updatedAt", video.getUpdatedAt());
        return map;
    }

    /**
     * 获取被举报对象信息
     */
    private Map<String, Object> getTargetInfo(Integer type, Long targetId) {
        Map<String, Object> targetInfo = new HashMap<>();
        targetInfo.put("id", targetId);

        switch (type) {
            case 1: // 视频
                Videos video = videosRepository.findById(targetId).orElse(null);
                if (video != null) {
                    targetInfo.put("type", "video");
                    targetInfo.put("title", video.getTitle());
                    targetInfo.put("description", video.getDescription());
                    targetInfo.put("cover", video.getCover());
                    targetInfo.put("videoUrl", video.getVideoUrl());
                    targetInfo.put("status", video.getStatus());
                    targetInfo.put("statusName", getVideoStatusName(video.getStatus()));
                    targetInfo.put("userId", video.getUserId());
                    targetInfo.put("viewCount", video.getViewCount() != null ? video.getViewCount() : 0);
                    targetInfo.put("likeCount", video.getLikeCount() != null ? video.getLikeCount() : 0);
                    targetInfo.put("commentCount", video.getCommentCount() != null ? video.getCommentCount() : 0);

                    // 获取视频发布者的状态
                    if (video.getUserId() != null) {
                        Users videoOwner = usersRepository.findById(video.getUserId()).orElse(null);
                        if (videoOwner != null) {
                            targetInfo.put("userStatus", videoOwner.getStatus());
                        }
                    }
                }
                break;
            case 2: // 用户
                Users user = usersRepository.findById(targetId).orElse(null);
                if (user != null) {
                    targetInfo.put("type", "user");
                    targetInfo.put("username", user.getUsername());
                    targetInfo.put("nickname", user.getNickname());
                    targetInfo.put("avatar", user.getAvatar());
                    targetInfo.put("status", user.getStatus());
                    targetInfo.put("userStatus", user.getStatus());
                }
                break;
            case 3: // 评论
                targetInfo.put("type", "comment");
                targetInfo.put("commentId", targetId);
                break;
            case 4: // 直播
                targetInfo.put("type", "live");
                targetInfo.put("liveId", targetId);
                break;
            default:
                targetInfo.put("type", "unknown");
        }

        return targetInfo;
    }

    /**
     * 从举报中获取需要封禁的用户ID
     */
    private Long getUserIdFromReport(Reports report) {
        if (report.getType() == 1 && report.getTargetId() != null) {
            // 举报类型是视频，获取视频发布者ID
            return videosRepository.findById(report.getTargetId())
                .map(Videos::getUserId)
                .orElse(null);
        } else if (report.getType() == 2 && report.getTargetId() != null) {
            // 举报类型是用户，直接返回被举报用户ID
            return report.getTargetId();
        }
        return null;
    }

    /**
     * 获取举报类型名称
     */
    private String getTypeName(Integer type) {
        if (type == null) return "未知";
        return switch (type) {
            case 1 -> "视频";
            case 2 -> "用户";
            case 3 -> "评论";
            case 4 -> "直播";
            default -> "未知";
        };
    }

    /**
     * 获取举报原因名称
     */
    private String getReasonName(Integer reason) {
        if (reason == null) return "未知";
        return switch (reason) {
            case 1 -> "垃圾信息";
            case 2 -> "违法违规";
            case 3 -> "色情内容";
            case 4 -> "暴力内容";
            case 5 -> "其他";
            default -> "未知";
        };
    }

    /**
     * 获取处理状态名称
     */
    private String getStatusName(Integer status) {
        if (status == null) return "未知";
        return switch (status) {
            case 0 -> "待处理";
            case 1 -> "已通过";
            case 2 -> "已驳回";
            case 3 -> "已处理";
            default -> "未知";
        };
    }

    /**
     * 获取处罚措施名称
     */
    private String getPenaltyName(Integer penalty) {
        if (penalty == null) return "无";
        return switch (penalty) {
            case 1 -> "警告";
            case 2 -> "限制";
            case 3 -> "封禁";
            default -> "无";
        };
    }

    /**
     * 获取视频状态名称
     * 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除，5-已下架
     */
    private String getVideoStatusName(Integer status) {
        if (status == null) return "未知";
        return switch (status) {
            case 0 -> "上传中";
            case 1 -> "处理中";
            case 2 -> "已完成";
            case 3 -> "处理失败";
            case 4 -> "已删除";
            case 5 -> "已下架";
            default -> "未知";
        };
    }
}
