package com.tiktok.admin.service;

import com.tiktok.admin.entity.Videos;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 后台视频管理服务接口
 */
public interface BkVideosService {

    /**
     * 分页查询所有视频
     */
    Page<Videos> getAllVideos(Pageable pageable);

    /**
     * 根据ID查询视频
     */
    Optional<Videos> getVideoById(Long videoId);

    /**
     * 分页条件查询视频
     */
    Page<Videos> searchVideos(String keyword, Integer status, Integer auditStatus,
                              LocalDateTime startDate, LocalDateTime endDate,
                              Pageable pageable);

    /**
     * 更新视频信息（标题、描述等）
     */
    Videos updateVideo(Long videoId, String title, String description);

    /**
     * 下架视频
     * 1. 更新视频状态为已下架(5)
     * 2. 删除ES缓存
     * 视频状态：0-上传中，1-处理中，2-已完成，3-处理失败，4-已删除，5-已下架
     */
    boolean takeDownVideo(Long videoId, Long operatorId, String reason);

    /**
     * 恢复上架视频
     * 1. 更新视频状态为已完成(2)
     * 2. 重置审核状态为通过(2)
     * 仅当视频状态为已下架(5)时才能恢复
     */
    boolean restoreVideo(Long videoId, Long operatorId);

    /**
     * 删除视频（物理删除，同时删除ES缓存）
     */
    boolean deleteVideo(Long videoId);

    /**
     * 统计视频数量
     */
    long countVideos();
}
