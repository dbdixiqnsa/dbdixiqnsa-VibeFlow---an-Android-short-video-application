package com.tiktok.admin.service;

import com.tiktok.admin.entity.Stores;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;

/**
 * 后台商品管理服务接口
 */
public interface BkProductsService {

    /**
     * 获取商品列表（分页）
     * @param pageable 分页参数
     * @param storeId 商家ID（可选）
     * @param keyword 关键词搜索（可选）
     * @param isActive 商品状态（可选，1-上架，0-下架）
     * @return 分页商品列表
     */
    Page<Map<String, Object>> getProductsPage(Pageable pageable, Long storeId, String keyword, Integer isActive);

    /**
     * 获取商家列表（下拉选择用）
     * @param keyword 关键词搜索
     * @return 商家列表
     */
    List<Map<String, Object>> getStoresForSelect(String keyword);

    /**
     * 获取商品详情
     * @param productId 商品ID
     * @return 商品详情
     */
    Map<String, Object> getProductDetail(Long productId);

    /**
     * 获取商品图片列表
     * @param productId 商品ID
     * @return 商品图片列表
     */
    List<Map<String, Object>> getProductImages(Long productId);

    /**
     * 更新商品状态（上架/下架）
     * @param productId 商品ID
     * @param isActive 状态
     * @return 更新后的商品
     */
    Map<String, Object> updateProductStatus(Long productId, Integer isActive);
}
