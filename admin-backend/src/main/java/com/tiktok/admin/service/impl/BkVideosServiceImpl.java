package com.tiktok.admin.service.impl;

import com.tiktok.admin.entity.Videos;
import com.tiktok.admin.repository.VideoElasticsearchRepository;
import com.tiktok.admin.repository.VideosRepository;
import com.tiktok.admin.service.BkVideosService;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 后台视频管理服务实现
 */
@Service
public class BkVideosServiceImpl implements BkVideosService {

    private static final Logger logger = LoggerFactory.getLogger(BkVideosServiceImpl.class);

    @Autowired
    private VideosRepository videosRepository;

    @Autowired
    private VideoElasticsearchRepository esRepository;

    @Override
    public Page<Videos> getAllVideos(Pageable pageable) {
        return videosRepository.findAll(pageable);
    }

    @Override
    public Optional<Videos> getVideoById(Long videoId) {
        return videosRepository.findById(videoId);
    }

    @Override
    public Page<Videos> searchVideos(String keyword, Integer status, Integer auditStatus,
                                      LocalDateTime startDate, LocalDateTime endDate,
                                      Pageable pageable) {
        Specification<Videos> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 关键词搜索（标题、描述或标签）
            if (StringUtils.hasText(keyword)) {
                String likePattern = "%" + keyword + "%";
                Predicate titleLike = cb.like(root.get("title"), likePattern);
                Predicate descLike = cb.like(root.get("description"), likePattern);
                // 标签是JSON格式，直接LIKE匹配标签中的关键词
                Predicate tagsLike = cb.like(root.get("tags"), likePattern);
                predicates.add(cb.or(titleLike, descLike, tagsLike));
            }

            // 视频状态筛选
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            // 审核状态筛选
            if (auditStatus != null) {
                predicates.add(cb.equal(root.get("auditStatus"), auditStatus));
            }

            // 创建时间范围
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), endDate));
            }

            // 排除已删除的视频(status=4)
            predicates.add(cb.notEqual(root.get("status"), 4));

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return videosRepository.findAll(spec, pageable);
    }

    @Override
    @Transactional
    public Videos updateVideo(Long videoId, String title, String description) {
        Videos video = videosRepository.findById(videoId)
                .orElseThrow(() -> new RuntimeException("视频不存在"));

        if (StringUtils.hasText(title)) {
            video.setTitle(title);
        }
        if (description != null) {
            video.setDescription(description);
        }
        video.setUpdatedAt(LocalDateTime.now());

        return videosRepository.save(video);
    }

    @Override
    @Transactional
    public boolean takeDownVideo(Long videoId, Long operatorId, String reason) {
        Videos video = videosRepository.findById(videoId).orElse(null);
        if (video == null) {
            logger.warn("下架视频失败：视频不存在, videoId={}", videoId);
            return false;
        }

        // 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除，5-已下架
        // 下架操作：将状态改为5（已下架，可恢复）
        video.setStatus(5);
        video.setAuditReason(reason);
        video.setAuditAdminId(operatorId);
        video.setAuditTime(LocalDateTime.now());
        video.setUpdatedAt(LocalDateTime.now());

        videosRepository.save(video);
        logger.info("视频已下架, videoId={}, operatorId={}, reason={}", videoId, operatorId, reason);

        // 删除 ES 缓存
        boolean esDeleted = esRepository.deleteVideo(videoId);
        if (!esDeleted) {
            logger.warn("ES缓存删除失败, videoId={}", videoId);
        }

        return true;
    }

    @Override
    @Transactional
    public boolean restoreVideo(Long videoId, Long operatorId) {
        Videos video = videosRepository.findById(videoId).orElse(null);
        if (video == null) {
            logger.warn("恢复视频失败：视频不存在, videoId={}", videoId);
            return false;
        }

        // 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除，5-已下架
        // 恢复上架：将状态改为2（已完成）
        if (video.getStatus() != 5) {
            logger.warn("恢复视频失败：视频未下架, videoId={}, status={}", videoId, video.getStatus());
            return false;
        }
        video.setStatus(2);
        // 审核状态：0-待审核，1-审核中，2-通过，3-拒绝
        // 恢复上架：将审核状态改为通过(2)
        video.setAuditStatus(2);
        video.setAuditReason(null);
        video.setAuditAdminId(operatorId);
        video.setAuditTime(LocalDateTime.now());
        video.setUpdatedAt(LocalDateTime.now());

        videosRepository.save(video);
        logger.info("视频已恢复上架, videoId={}, operatorId={}", videoId, operatorId);

        return true;
    }

    @Override
    @Transactional
    public boolean deleteVideo(Long videoId) {
        Videos video = videosRepository.findById(videoId).orElse(null);
        if (video == null) {
            logger.warn("删除视频失败：视频不存在, videoId={}", videoId);
            return false;
        }

        // 物理删除数据库记录
        videosRepository.delete(video);
        logger.info("视频已从数据库删除, videoId={}", videoId);

        // 删除 ES 缓存
        boolean esDeleted = esRepository.deleteVideo(videoId);
        if (!esDeleted) {
            logger.warn("ES缓存删除失败, videoId={}", videoId);
        }

        return true;
    }

    @Override
    public long countVideos() {
        return videosRepository.count();
    }
}
