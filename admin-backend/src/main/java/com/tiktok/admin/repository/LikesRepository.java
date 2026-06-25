package com.tiktok.admin.repository;

import com.tiktok.admin.entity.Likes;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * 点赞记录表 Repository
 */
@Repository
public interface LikesRepository extends JpaRepository<Likes, Long> {

    /**
     * 统计指定时间范围内的点赞数
     */
    long countByCreatedAtBetween(LocalDateTime startTime, LocalDateTime endTime);

    /**
     * 统计总点赞数
     */
    long count();
}