package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Comments;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * 评论表 Repository
 */
@Repository
public interface CommentsRepository extends JpaRepository<Comments, Long> {

    /**
     * 统计指定时间范围内的评论数
     */
    long countByCreatedAtBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 统计总评论数
     */
    long count();
}