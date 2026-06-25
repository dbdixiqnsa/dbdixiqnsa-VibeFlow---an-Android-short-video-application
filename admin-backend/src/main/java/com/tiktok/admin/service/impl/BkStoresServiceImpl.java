package com.tiktok.admin.service.impl;

import com.tiktok.admin.entity.*;
import com.tiktok.admin.repository.*;
import com.tiktok.admin.repository.ShopApplicationsRepository;
import com.tiktok.admin.repository.ShopApplicationDocumentsRepository;
import com.tiktok.admin.service.BkStoresService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 后台商家管理服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BkStoresServiceImpl implements BkStoresService {

    private final StoresRepository storesRepository;
    private final UsersRepository usersRepository;
    private final BkAdminUsersRepository bkAdminUsersRepository;
    private final ShopApplicationsRepository shopApplicationsRepository;
    private final ShopApplicationDocumentsRepository shopApplicationDocumentsRepository;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public Page<Map<String, Object>> getStoresPage(Pageable pageable, String keyword, String status) {
        Specification<Stores> spec = buildSpecification(keyword, status);
        Page<Stores> storesPage = storesRepository.findAll(spec, pageable);

        List<Map<String, Object>> content = storesPage.getContent().stream()
            .map(this::convertToMap)
            .collect(ArrayList::new, (list, item) -> list.add(item), ArrayList::addAll);

        return new PageImpl<>(content, pageable, storesPage.getTotalElements());
    }

    @Override
    public Map<String, Object> getStoreDetail(Long storeId) {
        log.info("开始获取商家详情，商家ID: {}", storeId);
        Stores store = storesRepository.findById(storeId)
            .orElseThrow(() -> new RuntimeException("商家不存在"));

        log.info("商家信息 - ID: {}, 名称: {}, 用户ID: {}, 申请ID: {}",
                 store.getId(), store.getName(), store.getUserId(), store.getApplicationId());

        Map<String, Object> result = convertToMap(store);

        // 获取用户信息和身份证信息
        Users user = usersRepository.findById(store.getUserId()).orElse(null);

        // 从shop_applications表获取详细信息
        if (store.getApplicationId() != null) {
            log.info("店铺 {} 关联的申请ID: {}", store.getId(), store.getApplicationId());
            var application = shopApplicationsRepository.findById(store.getApplicationId()).orElse(null);
            if (application != null) {
                log.info("找到申请记录，联系人姓名: {}, 身份证号: {}", application.getContactName(), application.getLegalPersonId());
                Map<String, Object> userInfo = new HashMap<>();

                // 从申请表获取真实姓名
                userInfo.put("realName", application.getContactName());

                // 从申请表获取身份证号
                String idCard = application.getLegalPersonId();
                log.info("原始身份证号: {}", idCard);
                if (idCard != null && idCard.length() > 4) {
                    String maskedIdCard = "**************" + idCard.substring(idCard.length() - 4);
                    userInfo.put("idCard", maskedIdCard);  // 脱敏后的身份证号
                    userInfo.put("fullIdCard", idCard);    // 完整身份证号
                    log.info("脱敏后身份证号: {}", maskedIdCard);
                } else {
                    userInfo.put("idCard", idCard);
                    userInfo.put("fullIdCard", idCard);
                    log.info("身份证号长度不足或为空: {}", idCard);
                }

                // 获取身份证照片
                var documents = shopApplicationDocumentsRepository.findByApplicationId(store.getApplicationId());
                log.info("找到 {} 个申请文档", documents.size());
                for (var doc : documents) {
                    String docType = doc.getDocType();
                    log.info("文档类型: {}, URL: {}", docType, doc.getUrl());

                    // 匹配身份证正面照片（国徽面）
                    if ("id_card_front".equals(docType)) {
                        userInfo.put("idCardFrontUrl", doc.getUrl());
                    }
                    // 匹配身份证反面照片（人像面）
                    else if ("id_card_back".equals(docType)) {
                        userInfo.put("idCardBackUrl", doc.getUrl());
                    }
                }

                // 如果没有找到对应的文档类型，设置为空
                if (!userInfo.containsKey("idCardFrontUrl")) {
                    userInfo.put("idCardFrontUrl", null);
                }
                if (!userInfo.containsKey("idCardBackUrl")) {
                    userInfo.put("idCardBackUrl", null);
                }

                result.put("user", userInfo);
            }
        } else if (user != null) {
            // 如果没有申请记录，但有用户信息，使用用户昵称作为后备
            Map<String, Object> userInfo = new HashMap<>();
            userInfo.put("realName", user.getNickname());
            userInfo.put("idCard", null);
            userInfo.put("idCardFrontUrl", null);
            userInfo.put("idCardBackUrl", null);
            result.put("user", userInfo);
        }

        return result;
    }

    @Override
    @Transactional
    public Map<String, Object> updateStoreStatus(Long storeId, String status, Long operatorId) {
        Stores store = storesRepository.findById(storeId)
            .orElseThrow(() -> new RuntimeException("商家不存在"));

        // 验证状态值
        if (!Arrays.asList("ACTIVE", "SUSPENDED", "CLOSED").contains(status.toUpperCase())) {
            throw new RuntimeException("无效的状态值");
        }

        store.setStatus(Stores.Status.valueOf(status.toUpperCase()));
        store.setUpdatedAt(LocalDateTime.now());

        Stores savedStore = storesRepository.save(store);

        log.info("管理员 {} 更新商家 {} 状态为 {}", operatorId, storeId, status);

        return convertToMap(savedStore);
    }

    @Override
    @Transactional
    public int batchUpdateStoreStatus(List<Long> storeIds, String status, Long operatorId) {
        if (storeIds == null || storeIds.isEmpty()) {
            return 0;
        }

        // 验证状态值
        if (!Arrays.asList("ACTIVE", "SUSPENDED", "CLOSED").contains(status.toUpperCase())) {
            throw new RuntimeException("无效的状态值");
        }

        List<Stores> stores = storesRepository.findAllById(storeIds);
        Stores.Status newStatus = Stores.Status.valueOf(status.toUpperCase());

        for (Stores store : stores) {
            store.setStatus(newStatus);
            store.setUpdatedAt(LocalDateTime.now());
        }

        storesRepository.saveAll(stores);

        log.info("管理员 {} 批量更新 {} 个商家状态为 {}", operatorId, stores.size(), status);

        return stores.size();
    }

    /**
     * 构建查询条件
     */
    private Specification<Stores> buildSpecification(String keyword, String status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

        // 关键词搜索（店铺名称）
        if (keyword != null && !keyword.trim().isEmpty()) {
            String searchKeyword = "%" + keyword.trim() + "%";
            predicates.add(cb.like(root.get("name"), searchKeyword));
        }

            // 状态筛选
            if (status != null && !status.trim().isEmpty()) {
                try {
                    Stores.Status statusEnum = Stores.Status.valueOf(status.toUpperCase());
                    predicates.add(cb.equal(root.get("status"), statusEnum));
                } catch (IllegalArgumentException e) {
                    // 无效状态值，忽略筛选条件
                    log.warn("无效的状态筛选值: {}", status);
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 将Stores实体转换为Map
     */
    private Map<String, Object> convertToMap(Stores store) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", store.getId());
        map.put("applicationId", store.getApplicationId());
        map.put("userId", store.getUserId());
        map.put("name", store.getName());
        map.put("status", store.getStatus().name());
        map.put("logoUrl", store.getLogoUrl());
        map.put("bannerUrl", store.getBannerUrl());
        map.put("licenseUrl", store.getLicenseUrl());
        map.put("contactPhone", store.getContactPhone());
        map.put("contactEmail", store.getContactEmail());
        map.put("address", store.getAddress());
        map.put("description", store.getDescription());
        map.put("createdAt", store.getCreatedAt());
        map.put("updatedAt", store.getUpdatedAt());

        // 计算营业额（这里暂时使用随机值，实际应该从订单表统计）
        map.put("revenue", calculateRevenue(store.getId()));

        return map;
    }

    @Override
    public Map<String, Object> getStoreRevenueStats(Long storeId, String startDate, String endDate) {
        log.info("开始获取商家营业额统计，商家ID: {}, 开始日期: {}, 结束日期: {}", storeId, startDate, endDate);

        // 验证商家是否存在
        Stores store = storesRepository.findById(storeId)
            .orElseThrow(() -> new RuntimeException("商家不存在"));

        Map<String, Object> stats = new HashMap<>();

        // 构建基础查询条件
        StringBuilder baseSql = new StringBuilder("FROM orders WHERE store_id = ? AND status = 'PAID'");
        List<Object> params = new ArrayList<>();
        params.add(storeId);

        // 添加时间范围条件
        if (startDate != null && !startDate.trim().isEmpty()) {
            baseSql.append(" AND created_at >= ?");
            params.add(startDate + " 00:00:00");
        }
        if (endDate != null && !endDate.trim().isEmpty()) {
            baseSql.append(" AND created_at <= ?");
            params.add(endDate + " 23:59:59");
        }

        try {
            // 总营业额
            String revenueSql = "SELECT IFNULL(SUM(paid_amount), 0) " + baseSql.toString();
            BigDecimal totalRevenue = jdbcTemplate.queryForObject(revenueSql, BigDecimal.class, params.toArray());
            stats.put("totalRevenue", totalRevenue != null ? totalRevenue : BigDecimal.ZERO);

            // 订单数量
            String orderCountSql = "SELECT COUNT(*) " + baseSql.toString();
            Integer orderCount = jdbcTemplate.queryForObject(orderCountSql, Integer.class, params.toArray());
            stats.put("orderCount", orderCount != null ? orderCount : 0);

            // 平均订单金额
            if (orderCount != null && orderCount > 0) {
                BigDecimal avgOrderAmount = totalRevenue.divide(BigDecimal.valueOf(orderCount), 2, BigDecimal.ROUND_HALF_UP);
                stats.put("avgOrderAmount", avgOrderAmount);
            } else {
                stats.put("avgOrderAmount", BigDecimal.ZERO);
            }

            // 今日营业额
            String todaySql = "SELECT IFNULL(SUM(paid_amount), 0) FROM orders WHERE store_id = ? AND status = 'PAID' AND DATE(created_at) = CURDATE()";
            BigDecimal todayRevenue = jdbcTemplate.queryForObject(todaySql, BigDecimal.class, storeId);
            stats.put("todayRevenue", todayRevenue != null ? todayRevenue : BigDecimal.ZERO);

            // 昨日营业额
            String yesterdaySql = "SELECT IFNULL(SUM(paid_amount), 0) FROM orders WHERE store_id = ? AND status = 'PAID' AND DATE(created_at) = DATE_SUB(CURDATE(), INTERVAL 1 DAY)";
            BigDecimal yesterdayRevenue = jdbcTemplate.queryForObject(yesterdaySql, BigDecimal.class, storeId);
            stats.put("yesterdayRevenue", yesterdayRevenue != null ? yesterdayRevenue : BigDecimal.ZERO);

            // 本周营业额
            String weekSql = "SELECT IFNULL(SUM(paid_amount), 0) FROM orders WHERE store_id = ? AND status = 'PAID' AND YEARWEEK(created_at, 1) = YEARWEEK(CURDATE(), 1)";
            BigDecimal weekRevenue = jdbcTemplate.queryForObject(weekSql, BigDecimal.class, storeId);
            stats.put("weekRevenue", weekRevenue != null ? weekRevenue : BigDecimal.ZERO);

            // 本月营业额
            String monthSql = "SELECT IFNULL(SUM(paid_amount), 0) FROM orders WHERE store_id = ? AND status = 'PAID' AND DATE_FORMAT(created_at, '%Y-%m') = DATE_FORMAT(CURDATE(), '%Y-%m')";
            BigDecimal monthRevenue = jdbcTemplate.queryForObject(monthSql, BigDecimal.class, storeId);
            stats.put("monthRevenue", monthRevenue != null ? monthRevenue : BigDecimal.ZERO);

            // 商家基本信息
            stats.put("storeId", store.getId());
            stats.put("storeName", store.getName());

        } catch (Exception e) {
            log.error("获取商家营业额统计失败，storeId={}", storeId, e);
            throw new RuntimeException("获取营业额统计失败: " + e.getMessage());
        }

        return stats;
    }

    /**
     * 计算商家营业额（这里是模拟计算，实际应该从订单表统计）
     */
    private BigDecimal calculateRevenue(Long storeId) {
        try {
            String sql = "SELECT IFNULL(SUM(paid_amount), 0) FROM orders WHERE store_id = ? AND status = 'PAID'";
            BigDecimal sum = jdbcTemplate.queryForObject(sql, BigDecimal.class, storeId);
            return sum == null ? BigDecimal.ZERO : sum;
        } catch (Exception e) {
            log.error("计算商家营业额失败，storeId={}", storeId, e);
            return BigDecimal.ZERO;
        }
    }
}