package com.tiktok.admin.service;

import com.tiktok.admin.entity.VideoTag;
import com.tiktok.admin.repository.VideoTagRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 视频标签管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoTagService {

    private final VideoTagRepository videoTagRepository;

    /**
     * 分页查询视频标签
     */
    public Page<VideoTag> getVideoTags(Pageable pageable) {
        return videoTagRepository.findAll(pageable);
    }

    /**
     * 根据分类查询视频标签
     */
    public Page<VideoTag> getVideoTagsByCategory(String category, Pageable pageable) {
        return videoTagRepository.findByTagCategory(category, pageable);
    }

    /**
     * 搜索标签
     */
    public Page<VideoTag> searchVideoTags(String keyword, Pageable pageable) {
        return videoTagRepository.findByTagNameContaining(keyword, pageable);
    }

    /**
     * 获取所有启用的标签（供App调用）
     */
    public List<VideoTag> getAllEnabledVideoTags() {
        return videoTagRepository.findAll();
    }

    /**
     * 获取热门标签
     */
    public List<VideoTag> getHotVideoTags(Integer minHotLevel) {
        return videoTagRepository.findByHotLevelGreaterThanOrderByHotLevelDesc(minHotLevel);
    }

    /**
     * 根据ID获取标签
     */
    public Optional<VideoTag> getVideoTagById(Long id) {
        return videoTagRepository.findById(id);
    }

    /**
     * 根据标签名称查询
     */
    public Optional<VideoTag> getVideoTagByTagName(String tagName) {
        return videoTagRepository.findByTagName(tagName);
    }

    /**
     * 根据分类查询标签
     */
    public List<VideoTag> getVideoTagsByCategory(String category) {
        return videoTagRepository.findByTagCategory(category);
    }

    /**
     * 创建视频标签
     */
    @Transactional
    public VideoTag createVideoTag(String tagName, String tagCategory, Integer hotLevel) {
        // 检查标签是否已存在
        if (videoTagRepository.findByTagName(tagName).isPresent()) {
            throw new RuntimeException("标签已存在: " + tagName);
        }

        VideoTag videoTag = new VideoTag();
        videoTag.setTagName(tagName);
        videoTag.setTagCategory(tagCategory);
        videoTag.setHotLevel(hotLevel != null ? hotLevel : 0);
        videoTag.setIsSystem(1);
        videoTag.setUsageCount(0);

        VideoTag saved = videoTagRepository.save(videoTag);
        log.info("创建视频标签: id={}, tagName={}", saved.getId(), tagName);
        return saved;
    }

    /**
     * 更新视频标签
     */
    @Transactional
    public VideoTag updateVideoTag(Long id, String tagName, String tagCategory, Integer hotLevel) {
        Optional<VideoTag> existingOpt = videoTagRepository.findById(id);
        if (existingOpt.isEmpty()) {
            throw new RuntimeException("标签不存在: " + id);
        }

        VideoTag videoTag = existingOpt.get();

        // 如果修改了标签名称，检查是否与其他标签重复
        if (tagName != null && !tagName.equals(videoTag.getTagName())) {
            if (videoTagRepository.findByTagName(tagName).isPresent()) {
                throw new RuntimeException("标签已存在: " + tagName);
            }
            videoTag.setTagName(tagName);
        }

        if (tagCategory != null) {
            videoTag.setTagCategory(tagCategory);
        }

        if (hotLevel != null) {
            videoTag.setHotLevel(hotLevel);
        }

        VideoTag saved = videoTagRepository.save(videoTag);
        log.info("更新视频标签: id={}", id);
        return saved;
    }

    /**
     * 删除视频标签
     */
    @Transactional
    public void deleteVideoTag(Long id) {
        if (!videoTagRepository.existsById(id)) {
            throw new RuntimeException("标签不存在: " + id);
        }
        videoTagRepository.deleteById(id);
        log.info("删除视频标签: id={}", id);
    }

    /**
     * 批量删除视频标签
     */
    @Transactional
    public void deleteVideoTags(List<Long> ids) {
        videoTagRepository.deleteAllById(ids);
        log.info("批量删除视频标签: ids={}", ids);
    }

    /**
     * 增加标签使用次数
     */
    @Transactional
    public void incrementUsageCount(Long id) {
        Optional<VideoTag> tagOpt = videoTagRepository.findById(id);
        if (tagOpt.isPresent()) {
            VideoTag tag = tagOpt.get();
            tag.setUsageCount(tag.getUsageCount() + 1);
            videoTagRepository.save(tag);
        }
    }

    /**
     * 根据标签名称批量增加使用次数
     * @param tagNames 标签名称列表
     */
    @Transactional
    public void incrementUsageCountByNames(List<String> tagNames) {
        if (tagNames == null || tagNames.isEmpty()) {
            return;
        }
        for (String tagName : tagNames) {
            Optional<VideoTag> tagOpt = videoTagRepository.findByTagName(tagName);
            if (tagOpt.isPresent()) {
                VideoTag tag = tagOpt.get();
                tag.setUsageCount(tag.getUsageCount() + 1);
                videoTagRepository.save(tag);
                log.info("增加标签使用次数: tagName={}, usageCount={}", tagName, tag.getUsageCount());
            }
        }
    }

    /**
     * 根据标签名称批量减少使用次数
     * @param tagNames 标签名称列表
     */
    @Transactional
    public void decrementUsageCountByNames(List<String> tagNames) {
        if (tagNames == null || tagNames.isEmpty()) {
            return;
        }
        for (String tagName : tagNames) {
            Optional<VideoTag> tagOpt = videoTagRepository.findByTagName(tagName);
            if (tagOpt.isPresent()) {
                VideoTag tag = tagOpt.get();
                if (tag.getUsageCount() > 0) {
                    tag.setUsageCount(tag.getUsageCount() - 1);
                    videoTagRepository.save(tag);
                    log.info("减少标签使用次数: tagName={}, usageCount={}", tagName, tag.getUsageCount());
                }
            }
        }
    }
}
