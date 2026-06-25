package com.tiktok.admin.controller;

import com.tiktok.admin.entity.Coupons;
import com.tiktok.admin.service.CouponService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 优惠券管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    /**
     * 获取优惠券列表（分页）
     */
    @GetMapping
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getCoupons(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortOrder) {

        try {
            Sort.Direction direction = "asc".equalsIgnoreCase(sortOrder) ? Sort.Direction.ASC : Sort.Direction.DESC;
            Sort sort = Sort.by(direction, sortBy);
            Pageable pageable = PageRequest.of(page, size, sort);

            Page<Map<String, Object>> couponsPage = couponService.getCouponsPage(pageable, keyword, type, status);

            return ResponseEntity.ok(Map.of(
                    "data", couponsPage.getContent(),
                    "total", couponsPage.getTotalElements(),
                    "page", couponsPage.getNumber(),
                    "size", couponsPage.getSize(),
                    "totalPages", couponsPage.getTotalPages()
            ));

        } catch (Exception e) {
            log.error("Failed to get coupons page", e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取优惠券列表失败: " + e.getMessage()));
        }
    }

    /**
     * 获取优惠券详情
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getCouponDetail(@PathVariable Long id) {
        try {
            Map<String, Object> coupon = couponService.getCouponDetail(id);
            return ResponseEntity.ok(coupon);

        } catch (Exception e) {
            log.error("Failed to get coupon detail: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取优惠券详情失败: " + e.getMessage()));
        }
    }

    /**
     * 创建优惠券
     */
    @PostMapping
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> createCoupon(@RequestBody Map<String, Object> request) {
        try {
            // 参数验证
            if (request.get("name") == null || ((String) request.get("name")).isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("message", "优惠券名称不能为空"));
            }
            if (request.get("type") == null || ((String) request.get("type")).isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("message", "优惠券类型不能为空"));
            }
            if (request.get("discountValue") == null) {
                return ResponseEntity.badRequest().body(Map.of("message", "优惠值不能为空"));
            }
            if (request.get("startTime") == null || request.get("endTime") == null) {
                return ResponseEntity.badRequest().body(Map.of("message", "有效期不能为空"));
            }

            Coupons coupon = couponService.createCoupon(request);
            return ResponseEntity.ok(Map.of(
                    "message", "创建成功",
                    "data", coupon.getId()
            ));

        } catch (Exception e) {
            log.error("Failed to create coupon", e);
            return ResponseEntity.badRequest().body(Map.of("message", "创建优惠券失败: " + e.getMessage()));
        }
    }

    /**
     * 更新优惠券
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> updateCoupon(@PathVariable Long id, @RequestBody Map<String, Object> request) {
        try {
            Coupons coupon = couponService.updateCoupon(id, request);
            return ResponseEntity.ok(Map.of(
                    "message", "更新成功",
                    "data", coupon.getId()
            ));

        } catch (Exception e) {
            log.error("Failed to update coupon: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "更新优惠券失败: " + e.getMessage()));
        }
    }

    /**
     * 删除优惠券
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> deleteCoupon(@PathVariable Long id) {
        try {
            couponService.deleteCoupon(id);
            return ResponseEntity.ok(Map.of("message", "删除成功"));

        } catch (Exception e) {
            log.error("Failed to delete coupon: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "删除优惠券失败: " + e.getMessage()));
        }
    }

    /**
     * 更新优惠券状态（上架/下架）
     */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> updateStatus(@PathVariable Long id, @RequestBody Map<String, Object> request) {
        try {
            Integer status = Integer.parseInt(request.get("status").toString());
            Coupons coupon = couponService.updateStatus(id, status);
            return ResponseEntity.ok(Map.of(
                    "message", status == 1 ? "上架成功" : "下架成功",
                    "data", coupon.getId()
            ));

        } catch (Exception e) {
            log.error("Failed to update coupon status: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "更新优惠券状态失败: " + e.getMessage()));
        }
    }

    /**
     * 获取优惠券领取记录
     */
    @GetMapping("/{id}/claims")
    @PreAuthorize("hasAuthority('system.view')")
    public ResponseEntity<?> getCouponClaims(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        try {
            Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "receivedAt"));
            Page<Map<String, Object>> claimsPage = couponService.getCouponClaims(id, pageable);

            return ResponseEntity.ok(Map.of(
                    "data", claimsPage.getContent(),
                    "total", claimsPage.getTotalElements(),
                    "page", claimsPage.getNumber(),
                    "size", claimsPage.getSize(),
                    "totalPages", claimsPage.getTotalPages()
            ));

        } catch (Exception e) {
            log.error("Failed to get coupon claims: {}", id, e);
            return ResponseEntity.badRequest().body(Map.of("message", "获取领取记录失败: " + e.getMessage()));
        }
    }
}
