package com.tiktok.admin.repository;

import com.tiktok.admin.entity.BkShopApplicationStatusHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 审批历史表 Repository
 */
@Repository
public interface BkShopApplicationStatusHistoryRepository extends JpaRepository<BkShopApplicationStatusHistory, Long> {

    /**
     * 根据申请ID查询历史记录，按时间倒序
     */
    List<BkShopApplicationStatusHistory> findByApplicationIdOrderByCreatedAtDesc(Long applicationId);

    /**
     * 根据申请ID分页查询历史记录
     */
    Page<BkShopApplicationStatusHistory> findByApplicationId(Long applicationId, Pageable pageable);
}