package com.tiktok.admin.repository;

import com.tiktok.admin.entity.ShopApplicationDocuments;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 申请材料表 Repository
 */
@Repository
public interface ShopApplicationDocumentsRepository extends JpaRepository<ShopApplicationDocuments, Long> {

    /**
     * 根据申请ID查询材料列表
     */
    List<ShopApplicationDocuments> findByApplicationId(Long applicationId);
}