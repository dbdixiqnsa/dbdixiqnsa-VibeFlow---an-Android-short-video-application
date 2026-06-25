package com.tiktok.admin.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;

/**
 * 后台商家管理服务接口
 */
public interface BkStoresService {

    /**
     * 分页获取商家列表
     * @param pageable 分页参数
     * @param keyword 搜索关键词
     * @param status 状态筛选
     * @return 商家分页数据
     */
    Page<Map<String, Object>> getStoresPage(Pageable pageable, String keyword, String status);

    /**
     * 获取商家详情
     * @param storeId 商家ID
     * @return 商家详情
     */
    Map<String, Object> getStoreDetail(Long storeId);

    /**
     * 更新商家状态
     * @param storeId 商家ID
     * @param status 新状态
     * @param operatorId 操作人ID
     * @return 更新后的商家信息
     */
    Map<String, Object> updateStoreStatus(Long storeId, String status, Long operatorId);

    /**
     * 批量更新商家状态
     * @param storeIds 商家ID列表
     * @param status 新状态
     * @param operatorId 操作人ID
     * @return 更新的商家数量
     */
    int batchUpdateStoreStatus(List<Long> storeIds, String status, Long operatorId);

    /**
     * 获取商家营业额统计信息
     * @param storeId 商家ID
     * @param startDate 开始日期（可选）
     * @param endDate 结束日期（可选）
     * @return 营业额统计数据
     */
    Map<String, Object> getStoreRevenueStats(Long storeId, String startDate, String endDate);
}