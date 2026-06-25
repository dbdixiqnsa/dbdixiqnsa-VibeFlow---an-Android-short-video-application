package com.tiktok.admin.repository;

import com.tiktok.admin.entity.VideoTag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VideoTagRepository extends JpaRepository<VideoTag, Long> {

    // 根据标签名称查询
    Optional<VideoTag> findByTagName(String tagName);

    // 根据标签分类查询
    List<VideoTag> findByTagCategory(String tagCategory);

    // 根据标签分类分页查询
    Page<VideoTag> findByTagCategory(String tagCategory, Pageable pageable);

    // 查找热门标签（按热度排序）
    List<VideoTag> findByHotLevelGreaterThanOrderByHotLevelDesc(Integer hotLevel);

    // 查找系统标签
    List<VideoTag> findByIsSystem(Integer isSystem);

    // 根据热度等级分页查询
    Page<VideoTag> findByHotLevelGreaterThan(Integer hotLevel, Pageable pageable);

    // 检查标签名称是否存在
    boolean existsByTagName(String tagName);

    // 根据ID和分类查询
    Optional<VideoTag> findByIdAndTagCategory(Long id, String tagCategory);

    // 搜索标签（按名称模糊查询）
    Page<VideoTag> findByTagNameContaining(String keyword, Pageable pageable);
}
