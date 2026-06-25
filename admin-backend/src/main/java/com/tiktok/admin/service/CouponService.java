package com.tiktok.admin.service;

import com.tiktok.admin.entity.Coupons;
import com.tiktok.admin.entity.UserCoupons;
import com.tiktok.admin.repository.CouponsRepository;
import com.tiktok.admin.repository.UserCouponsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 优惠券管理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponService {

    private final CouponsRepository couponsRepository;
    private final UserCouponsRepository userCouponsRepository;

    /**
     * 获取优惠券列表（分页）
     */
    public Page<Map<String, Object>> getCouponsPage(Pageable pageable, String keyword, String type, Integer status) {
        Page<Coupons> couponsPage;

        if (keyword != null && !keyword.isEmpty()) {
            List<Coupons> allCoupons = couponsRepository.findByNameContainingIgnoreCase(keyword);
            // 手动分页
            int start = (int) pageable.getOffset();
            int end = Math.min(start + pageable.getPageSize(), allCoupons.size());
            List<Coupons> paged = start < allCoupons.size() ? allCoupons.subList(start, end) : Collections.emptyList();
            couponsPage = new org.springframework.data.domain.PageImpl<>(paged, pageable, allCoupons.size());
        } else if (type != null && !type.isEmpty()) {
            try {
                Coupons.CouponType couponType = Coupons.CouponType.valueOf(type.toUpperCase());
                List<Coupons> allCoupons = couponsRepository.findByType(couponType);
                int start = (int) pageable.getOffset();
                int end = Math.min(start + pageable.getPageSize(), allCoupons.size());
                List<Coupons> paged = start < allCoupons.size() ? allCoupons.subList(start, end) : Collections.emptyList();
                couponsPage = new org.springframework.data.domain.PageImpl<>(paged, pageable, allCoupons.size());
            } catch (IllegalArgumentException e) {
                couponsPage = couponsRepository.findAll(pageable);
            }
        } else if (status != null) {
            List<Coupons> allCoupons = couponsRepository.findByStatus(status);
            int start = (int) pageable.getOffset();
            int end = Math.min(start + pageable.getPageSize(), allCoupons.size());
            List<Coupons> paged = start < allCoupons.size() ? allCoupons.subList(start, end) : Collections.emptyList();
            couponsPage = new org.springframework.data.domain.PageImpl<>(paged, pageable, allCoupons.size());
        } else {
            couponsPage = couponsRepository.findAll(pageable);
        }

        return couponsPage.map(this::convertToMap);
    }

    /**
     * 获取优惠券详情
     */
    public Map<String, Object> getCouponDetail(Long id) {
        Coupons coupon = couponsRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("优惠券不存在"));

        Map<String, Object> result = convertToMap(coupon);

        // 统计信息
        long claimedCount = userCouponsRepository.countByCouponId(id);
        long usedCount = userCouponsRepository.countByCouponIdAndStatus(id, UserCoupons.UserCouponStatus.USED);
        long expiredCount = userCouponsRepository.countByCouponIdAndStatusAndExpireAtBefore(
                id, UserCoupons.UserCouponStatus.EXPIRED, LocalDateTime.now());

        result.put("claimedCount", claimedCount);
        result.put("usedCount", usedCount);
        result.put("expiredCount", expiredCount);
        result.put("unusedCount", claimedCount - usedCount - expiredCount);

        return result;
    }

    /**
     * 创建优惠券
     */
    @Transactional
    public Coupons createCoupon(Map<String, Object> request) {
        Coupons coupon = new Coupons();

        coupon.setName((String) request.get("name"));
        String typeStr = (String) request.get("type");
        coupon.setType(Coupons.CouponType.valueOf(typeStr.toUpperCase()));

        Object thresholdAmount = request.get("thresholdAmount");
        if (thresholdAmount != null) {
            coupon.setThresholdAmount(new BigDecimal(thresholdAmount.toString()));
        } else {
            coupon.setThresholdAmount(BigDecimal.ZERO);
        }

        coupon.setDiscountValue(new BigDecimal(request.get("discountValue").toString()));

        Object maxDiscountAmount = request.get("maxDiscountAmount");
        if (maxDiscountAmount != null && !maxDiscountAmount.toString().isEmpty()) {
            coupon.setMaxDiscountAmount(new BigDecimal(maxDiscountAmount.toString()));
        }

        Object totalCount = request.get("totalCount");
        if (totalCount != null && !totalCount.toString().isEmpty()) {
            coupon.setTotalCount(Integer.parseInt(totalCount.toString()));
        }

        coupon.setClaimedCount(0);

        Object isPermanent = request.get("isPermanent");
        coupon.setIsPermanent(isPermanent != null ? Integer.parseInt(isPermanent.toString()) : 0);

        // 永久有效时，清除日期
        if (coupon.getIsPermanent() != null && coupon.getIsPermanent() == 1) {
            coupon.setStartTime(null);
            coupon.setEndTime(null);
        } else {
            String startTime = (String) request.get("startTime");
            String endTime = (String) request.get("endTime");
            if (startTime != null && !startTime.isEmpty()) {
                coupon.setStartTime(LocalDateTime.parse(startTime));
            }
            if (endTime != null && !endTime.isEmpty()) {
                coupon.setEndTime(LocalDateTime.parse(endTime));
            }
        }

        Object description = request.get("description");
        coupon.setDescription(description != null ? (String) description : null);

        Object status = request.get("status");
        coupon.setStatus(status != null ? Integer.parseInt(status.toString()) : 1);

        Object isNewUserOnly = request.get("isNewUserOnly");
        coupon.setIsNewUserOnly(isNewUserOnly != null ? Integer.parseInt(isNewUserOnly.toString()) : 0);

        coupon.setCreatedAt(LocalDateTime.now());
        coupon.setUpdatedAt(LocalDateTime.now());

        return couponsRepository.save(coupon);
    }

    /**
     * 更新优惠券
     */
    @Transactional
    public Coupons updateCoupon(Long id, Map<String, Object> request) {
        Coupons coupon = couponsRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("优惠券不存在"));

        if (request.containsKey("name")) {
            coupon.setName((String) request.get("name"));
        }
        if (request.containsKey("type")) {
            coupon.setType(Coupons.CouponType.valueOf(((String) request.get("type")).toUpperCase()));
        }
        if (request.containsKey("thresholdAmount")) {
            coupon.setThresholdAmount(new BigDecimal(request.get("thresholdAmount").toString()));
        }
        if (request.containsKey("discountValue")) {
            coupon.setDiscountValue(new BigDecimal(request.get("discountValue").toString()));
        }
        if (request.containsKey("maxDiscountAmount")) {
            Object maxDiscountAmount = request.get("maxDiscountAmount");
            if (maxDiscountAmount != null && !maxDiscountAmount.toString().isEmpty()) {
                coupon.setMaxDiscountAmount(new BigDecimal(maxDiscountAmount.toString()));
            }
        }
        if (request.containsKey("description")) {
            coupon.setDescription((String) request.get("description"));
        }
        if (request.containsKey("status")) {
            coupon.setStatus(Integer.parseInt(request.get("status").toString()));
        }
        if (request.containsKey("isNewUserOnly")) {
            coupon.setIsNewUserOnly(Integer.parseInt(request.get("isNewUserOnly").toString()));
        }
        if (request.containsKey("isPermanent")) {
            coupon.setIsPermanent(Integer.parseInt(request.get("isPermanent").toString()));
        }
        // 永久有效时，清除日期
        if (coupon.getIsPermanent() != null && coupon.getIsPermanent() == 1) {
            coupon.setStartTime(null);
            coupon.setEndTime(null);
        } else {
            if (request.containsKey("startTime") && request.get("startTime") != null) {
                coupon.setStartTime(LocalDateTime.parse((String) request.get("startTime")));
            }
            if (request.containsKey("endTime") && request.get("endTime") != null) {
                coupon.setEndTime(LocalDateTime.parse((String) request.get("endTime")));
            }
        }

        coupon.setUpdatedAt(LocalDateTime.now());

        return couponsRepository.save(coupon);
    }

    /**
     * 删除优惠券（下架）
     */
    @Transactional
    public void deleteCoupon(Long id) {
        Coupons coupon = couponsRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("优惠券不存在"));

        // 检查是否有用户已领取
        long claimedCount = userCouponsRepository.countByCouponId(id);
        if (claimedCount > 0) {
            // 有用户领取过，仅下架不可再领
            coupon.setStatus(0);
            coupon.setUpdatedAt(LocalDateTime.now());
            couponsRepository.save(coupon);
        } else {
            // 没有用户领取，可以删除
            couponsRepository.deleteById(id);
        }
    }

    /**
     * 更新优惠券状态
     */
    @Transactional
    public Coupons updateStatus(Long id, Integer status) {
        Coupons coupon = couponsRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("优惠券不存在"));

        coupon.setStatus(status);
        coupon.setUpdatedAt(LocalDateTime.now());

        return couponsRepository.save(coupon);
    }

    /**
     * 获取优惠券领取记录
     */
    public Page<Map<String, Object>> getCouponClaims(Long couponId, Pageable pageable) {
        Page<UserCoupons> claimsPage = userCouponsRepository.findByCouponIdOrderByReceivedAtDesc(couponId, pageable);
        return claimsPage.map(this::convertClaimToMap);
    }

    /**
     * 转换为Map用于返回
     */
    private Map<String, Object> convertToMap(Coupons coupon) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", coupon.getId());
        map.put("name", coupon.getName());
        map.put("type", coupon.getType() != null ? coupon.getType().name() : null);
        map.put("thresholdAmount", coupon.getThresholdAmount());
        map.put("discountValue", coupon.getDiscountValue());
        map.put("maxDiscountAmount", coupon.getMaxDiscountAmount());
        map.put("totalCount", coupon.getTotalCount());
        map.put("claimedCount", coupon.getClaimedCount());
        map.put("remainingCount", coupon.getTotalCount() != null ? coupon.getTotalCount() - coupon.getClaimedCount() : null);
        map.put("startTime", coupon.getStartTime());
        map.put("endTime", coupon.getEndTime());
        map.put("description", coupon.getDescription());
        map.put("status", coupon.getStatus());
        map.put("isNewUserOnly", coupon.getIsNewUserOnly());
        map.put("isPermanent", coupon.getIsPermanent());
        map.put("createdAt", coupon.getCreatedAt());
        map.put("updatedAt", coupon.getUpdatedAt());

        // 类型描述
        if (coupon.getType() != null) {
            switch (coupon.getType()) {
                case FULL_REDUCE:
                    map.put("typeDesc", "满减券");
                    map.put("discountDesc", "满" + coupon.getThresholdAmount().setScale(0) + "元减" + coupon.getDiscountValue().setScale(0) + "元");
                    break;
                case DISCOUNT:
                    BigDecimal discountRate = coupon.getDiscountValue().multiply(new BigDecimal("10"));
                    if (coupon.getMaxDiscountAmount() != null) {
                        map.put("typeDesc", "折扣券");
                        map.put("discountDesc", "打" + discountRate.setScale(1) + "折(最高减" + coupon.getMaxDiscountAmount().setScale(0) + "元)");
                    } else {
                        map.put("typeDesc", "折扣券");
                        map.put("discountDesc", "打" + discountRate.setScale(1) + "折");
                    }
                    break;
            }
        }

        // 有效期描述（是否永久有效）
        if (coupon.getIsPermanent() != null && coupon.getIsPermanent() == 1) {
            map.put("validityDesc", "永久有效");
        } else {
            map.put("validityDesc", formatDate(coupon.getStartTime()) + " 至 " + formatDate(coupon.getEndTime()));
        }

        // 状态描述
        if (coupon.getStatus() != null) {
            map.put("statusDesc", coupon.getStatus() == 1 ? "上架" : "下架");
        }

        return map;
    }

    private String formatDate(LocalDateTime dateTime) {
        if (dateTime == null) return "";
        return dateTime.toLocalDate().toString();
    }

    /**
     * 转换领取记录
     */
    private Map<String, Object> convertClaimToMap(UserCoupons claim) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", claim.getId());
        map.put("userId", claim.getUserId());
        map.put("couponId", claim.getCouponId());
        map.put("status", claim.getStatus() != null ? claim.getStatus().name() : null);
        map.put("receivedAt", claim.getReceivedAt());
        map.put("usedAt", claim.getUsedAt());
        map.put("usedOrderId", claim.getUsedOrderId());
        map.put("expireAt", claim.getExpireAt());
        map.put("isPermanent", claim.getIsPermanent());

        if (claim.getStatus() != null) {
            switch (claim.getStatus()) {
                case UNUSED:
                    map.put("statusDesc", "未使用");
                    break;
                case USED:
                    map.put("statusDesc", "已使用");
                    break;
                case EXPIRED:
                    map.put("statusDesc", "已过期");
                    break;
            }
        }

        return map;
    }
}
