package com.tiktok.admin.repository;

import com.tiktok.admin.entity.LiveRooms;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

/**
 * 直播间表 Repository
 */
@Repository
public interface LiveRoomsRepository extends JpaRepository<LiveRooms, Long> {

    /**
     * 根据状态统计直播间数
     */
    long countByStatus(Integer status);

    /**
     * 统计活跃直播间的总观众数
     */
    @Query("SELECT COALESCE(SUM(l.viewerCount), 0) FROM LiveRooms l WHERE l.status = 1")
    long sumViewerCountByStatus(Integer status);
}