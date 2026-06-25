package com.tiktok.merchant.controller;

import com.tiktok.merchant.config.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 商家后台退款管理控制器（支持多商品退款、7天自动同意）
 */
@RestController
@RequestMapping("/api/refunds")
public class RefundController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtil jwtUtil;

    private static final int AUTO_APPROVE_DAYS = 7;

    /**
     * 验证token并返回用户信息
     */
    private Map<String, Object> validateToken(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        try {
            String token = authHeader.substring(7);
            if (!jwtUtil.validateToken(token)) {
                return null;
            }
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            return Map.of(
                "token", token,
                "userId", userId != null ? userId : 0L,
                "storeId", storeId != null ? storeId : 0L
            );
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 获取待审批的退款列表
     */
    @GetMapping("/pending")
    public ResponseEntity<?> getPendingRefunds(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            System.out.println("===== DEBUG: getPendingRefunds =====");
            System.out.println("storeId: " + storeId);

            // 先检查该店铺是否有退款商品
            String debugStoreItemsSql = """
                SELECT DISTINCT ri.refund_request_id, ri.store_id, ri.product_title, ri.refund_status
                FROM refund_items ri
                WHERE ri.store_id = ?
                """;
            var debugStoreItems = jdbcTemplate.queryForList(debugStoreItemsSql, storeId);
            System.out.println("Debug - 该店铺的退款商品: " + debugStoreItems);

            // 查询该店铺相关的待审批退款申请
            // 使用 EXISTS 子查询确保只返回该店铺有参与退款商品的退款申请
            String sql = """
                SELECT DISTINCT
                    rr.id,
                    rr.order_id,
                    o.order_no,
                    rr.user_id,
                    rr.amount,
                    rr.reason,
                    rr.status,
                    rr.refund_scope,
                    rr.need_return,
                    rr.deadline,
                    rr.created_at
                FROM refund_requests rr
                JOIN orders o ON rr.order_id = o.id
                WHERE rr.status = 'PENDING'
                AND EXISTS (
                    SELECT 1 FROM refund_items ri
                    WHERE ri.refund_request_id = rr.id
                    AND ri.store_id = ?
                )
                ORDER BY rr.created_at DESC
                """;

            var refunds = jdbcTemplate.queryForList(sql, storeId);

            return ResponseEntity.ok(Map.of(
                "refundRequests", refunds,
                "total", refunds.size()
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询失败：" + e.getMessage()));
        }
    }

    /**
     * 获取退款详情（包含商品明细）
     */
    @GetMapping("/{refundId}")
    public ResponseEntity<?> getRefundDetail(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long refundId) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            // 先验证该退款是否属于当前商家的店铺
            String checkStoreSql = """
                SELECT COUNT(*) FROM refund_items
                WHERE refund_request_id = ? AND store_id = ?
                """;
            Integer itemCount = jdbcTemplate.queryForObject(checkStoreSql, Integer.class, refundId, storeId);
            if (itemCount == null || itemCount == 0) {
                return ResponseEntity.status(403).body(Map.of("error", "无权查看此退款详情"));
            }

            // 查询退款详情
            String refundSql = """
                SELECT
                    rr.id,
                    rr.order_id,
                    o.order_no,
                    rr.user_id,
                    rr.amount,
                    rr.reason,
                    rr.status,
                    rr.reject_reason,
                    rr.reviewed_by,
                    rr.reviewed_at,
                    rr.created_at,
                    rr.updated_at,
                    rr.refund_scope,
                    rr.need_return,
                    rr.return_status,
                    rr.return_address,
                    rr.return_logistics,
                    rr.return_tracking_number,
                    rr.merchant_remark,
                    rr.deadline,
                    rr.auto_approved,
                    rr.auto_approved_at,
                    o.total_amount as order_total_amount,
                    o.paid_amount as order_paid_amount,
                    o.status as order_status
                FROM refund_requests rr
                JOIN orders o ON rr.order_id = o.id
                WHERE rr.id = ?
                """;

            var refund = jdbcTemplate.queryForMap(refundSql, refundId);

            // 查询该店铺的退款商品明细
            String itemsSql = """
                SELECT
                    ri.id,
                    ri.order_item_id,
                    ri.store_id,
                    ri.product_id,
                    ri.sku_id,
                    ri.product_title,
                    ri.sku_attrs,
                    ri.quantity,
                    ri.unit_price,
                    ri.subtotal,
                    ri.refund_status,
                    ri.merchant_remark,
                    ri.reviewed_by,
                    ri.reviewed_at
                FROM refund_items ri
                WHERE ri.refund_request_id = ?
                AND ri.store_id = ?
                ORDER BY ri.id
                """;

            var items = jdbcTemplate.queryForList(itemsSql, refundId, storeId);

            return ResponseEntity.ok(Map.of(
                "refundRequest", refund,
                "items", items
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询失败：" + e.getMessage()));
        }
    }

    /**
     * 获取商家待处理的退款商品明细
     */
    @GetMapping("/items/pending")
    public ResponseEntity<?> getPendingItems(@RequestHeader(value = "Authorization", required = false) String authHeader) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            // 查询该店铺待处理的退款商品
            String sql = """
                SELECT
                    ri.id as item_id,
                    ri.refund_request_id,
                    rr.order_id,
                    o.order_no,
                    ri.order_item_id,
                    ri.product_title,
                    ri.sku_attrs,
                    ri.quantity,
                    ri.subtotal,
                    ri.refund_status,
                    rr.user_id,
                    rr.reason,
                    rr.created_at,
                    rr.deadline
                FROM refund_items ri
                JOIN refund_requests rr ON rr.id = ri.refund_request_id
                JOIN orders o ON o.id = rr.order_id
                WHERE ri.store_id = ?
                AND ri.refund_status = 'PENDING'
                AND rr.status IN ('PENDING', 'PROCESSING')
                ORDER BY rr.created_at DESC
                """;

            var items = jdbcTemplate.queryForList(sql, storeId);

            return ResponseEntity.ok(Map.of(
                "items", items,
                "total", items.size()
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询失败：" + e.getMessage()));
        }
    }

    /**
     * 同意退款（支持按商品明细审批）
     */
    @PostMapping("/{refundId}/approve")
    public ResponseEntity<?> approveRefund(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long refundId,
            @RequestBody(required = false) Map<String, Object> body) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long reviewedBy = (Long) tokenInfo.get("userId");
            Long storeId = (Long) tokenInfo.get("storeId");

            // 处理请求参数
            Integer needReturn = 1;  // 默认需要退货
            String returnAddress = null;
            List<Long> itemIds = null;

            if (body != null) {
                Object needReturnObj = body.get("needReturn");
                if (needReturnObj != null) {
                    needReturn = "1".equals(needReturnObj.toString()) || Boolean.TRUE.equals(needReturnObj) ? 1 : 0;
                }
                Object returnAddrObj = body.get("returnAddress");
                if (returnAddrObj != null) {
                    returnAddress = returnAddrObj.toString();
                }

                // 获取要审批的商品ID列表
                Object itemIdsObj = body.get("itemIds");
                if (itemIdsObj instanceof List) {
                    itemIds = new ArrayList<>();
                    for (Object itemId : (List<?>) itemIdsObj) {
                        itemIds.add(((Number) itemId).longValue());
                    }
                }
            }

            // 验证退款申请存在且状态为待审批
            String checkSql = "SELECT id, status, order_id, amount FROM refund_requests WHERE id = ?";
            var refundInfo = jdbcTemplate.queryForMap(checkSql, refundId);

            String status = (String) refundInfo.get("status");
            
            // 验证该退款是否属于当前商家的店铺
            String checkStoreSql = "SELECT COUNT(*) FROM refund_items WHERE refund_request_id = ? AND store_id = ?";
            Integer itemCount = jdbcTemplate.queryForObject(checkStoreSql, Integer.class, refundId, storeId);
            if (itemCount == null || itemCount == 0) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此退款"));
            }
            
            // 允许 PENDING、PROCESSING 和 AUTO_APPROVED 状态的退款进行操作
            // AUTO_APPROVED 状态需要商家确认后才能生效
            if (!"PENDING".equals(status) && !"PROCESSING".equals(status) && !"AUTO_APPROVED".equals(status)) {
                return ResponseEntity.badRequest().body(Map.of("error", "当前退款状态不支持此操作，请刷新后重试"));
            }

            // 初始化时间变量（在所有SQL操作之前）
            LocalDateTime now = LocalDateTime.now();
            String nowStr = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            // 如果是 AUTO_APPROVED 状态，先取消自动批准，让商家可以手动处理
            if ("AUTO_APPROVED".equals(status)) {
                String cancelAutoApproveSql = """
                    UPDATE refund_requests
                    SET status = 'PENDING',
                        auto_approved = 0,
                        auto_approved_at = NULL,
                        updated_at = ?
                    WHERE id = ?
                    """;
                jdbcTemplate.update(cancelAutoApproveSql, nowStr, refundId);

                // 同时删除关联的自动批准任务
                String deleteJobSql = """
                    DELETE FROM refund_auto_approve_jobs
                    WHERE refund_request_id = ?
                    AND status = 'PENDING'
                    """;
                jdbcTemplate.update(deleteJobSql, refundId);

                System.out.println("DEBUG: 已删除退款申请 " + refundId + " 的自动批准任务，状态改回 PENDING");
            }

            // 如果退款状态是 PENDING 或 PROCESSING（商家在7天内主动处理），
            // 也需要删除自动批准任务
            if ("PENDING".equals(status) || "PROCESSING".equals(status)) {
                String deleteJobSql = """
                    DELETE FROM refund_auto_approve_jobs
                    WHERE refund_request_id = ?
                    AND status = 'PENDING'
                    """;
                int deleted = jdbcTemplate.update(deleteJobSql, refundId);
                if (deleted > 0) {
                    System.out.println("DEBUG: 已删除退款申请 " + refundId + " 的自动批准任务（商家主动处理）");
                }
            }

            Long orderId = ((Number) refundInfo.get("order_id")).longValue();

            // 更新指定的退款商品明细状态
            StringBuilder updateItemsSql = new StringBuilder("""
                UPDATE refund_items
                SET refund_status = 'APPROVED',
                    reviewed_by = ?,
                    reviewed_at = ?,
                    updated_at = ?
                WHERE refund_request_id = ? AND store_id = ? AND refund_status = 'PENDING'
                """);

            if (itemIds != null && !itemIds.isEmpty()) {
                updateItemsSql.append(" AND id IN (");
                for (int i = 0; i < itemIds.size(); i++) {
                    if (i > 0) updateItemsSql.append(",");
                    updateItemsSql.append("?");
                }
                updateItemsSql.append(")");
                jdbcTemplate.update(updateItemsSql.toString(),
                    concatParams(new Object[]{reviewedBy, nowStr, nowStr, refundId, storeId}, itemIds.toArray()));
            } else {
                // 审批所有该店铺的待处理商品
                jdbcTemplate.update(updateItemsSql.toString(), reviewedBy, nowStr, nowStr, refundId, storeId);
            }

            // 检查是否所有商品都已审批完成
            String checkAllItemsSql = """
                SELECT COUNT(*) FROM refund_items
                WHERE refund_request_id = ? AND refund_status = 'PENDING'
                """;
            Integer pendingCount = jdbcTemplate.queryForObject(checkAllItemsSql, Integer.class, refundId);

            if (pendingCount == 0) {
                // 所有商品都已审批，重新计算退款申请状态
                updateRefundRequestStatus(refundId, orderId, nowStr);

                // 更新已同意的退款项对应的订单项状态
                String updateOrderItemsSql = """
                    UPDATE order_items oi
                    SET oi.refund_status = 'APPROVED',
                        oi.refund_request_id = ?,
                        oi.updated_at = ?
                    WHERE oi.id IN (
                        SELECT order_item_id FROM refund_items
                        WHERE refund_request_id = ? AND refund_status = 'APPROVED'
                    )
                    """;
                jdbcTemplate.update(updateOrderItemsSql, refundId, nowStr, refundId);

                // 检查订单是否需要更新状态
                checkAndUpdateOrderRefundStatus(orderId, nowStr);
            } else {
                // 还有待处理的商品，更新状态为处理中
                String updateRefundSql = """
                    UPDATE refund_requests
                    SET status = 'PROCESSING',
                        updated_at = ?
                    WHERE id = ?
                    """;
                jdbcTemplate.update(updateRefundSql, nowStr, refundId);

                // 立即更新已同意的退款项对应的订单项状态
                // 只更新本次审批的、状态为 APPROVED 的退款项对应的订单项
                String updateApprovedOrderItemsSql = """
                    UPDATE order_items oi
                    SET oi.refund_status = 'APPROVED',
                        oi.refund_request_id = ?,
                        oi.updated_at = ?
                    WHERE oi.id IN (
                        SELECT ri.order_item_id FROM refund_items ri
                        WHERE ri.refund_request_id = ? AND ri.refund_status = 'APPROVED'
                    )
                    """;
                jdbcTemplate.update(updateApprovedOrderItemsSql, refundId, nowStr, refundId);
                System.out.println("===== 部分商品已同意，更新对应订单项状态 =====");
                System.out.println("refundId: " + refundId + ", orderId: " + orderId);
            }

            // 更新支付记录状态
            String updatePaymentSql = """
                UPDATE payments
                SET status = 'REFUNDED',
                    updated_at = ?
                WHERE order_id = ? AND status = 'SUCCESS'
                """;
            jdbcTemplate.update(updatePaymentSql, nowStr, orderId);

            // 更新 order_merchants 表的退款状态
            updateOrderMerchantRefundStatus(orderId, storeId, refundId, nowStr);

            // 检查是否存在未申请退款的商品
            String nonRefundItemsSql = "SELECT COUNT(*) FROM order_items WHERE order_id = ? AND refund_status = 'NONE'";
            Integer nonRefundCount = jdbcTemplate.queryForObject(nonRefundItemsSql, Integer.class, orderId);

            // 只有当所有退款项都处理完成时，才更新订单状态为已退款
            // 否则保持退款中状态，等待其他商品处理
            if (pendingCount == 0) {
                // 所有商品都已审批完成，检查是否需要将订单状态更新为已退款
                finalizeOrderRefundStatus(orderId, nowStr);
            } else if (nonRefundCount > 0) {
                // 有商品没有申请退款，保持原始订单状态
                System.out.println("===== approveRefund: 部分商品退款中但有商品未申请退款，订单状态保持不变 =====");
                System.out.println("orderId: " + orderId + ", nonRefundCount: " + nonRefundCount);
            } else {
                // 所有商品都在退款中，更新订单状态为退款中
                String updateOrderStatusSql = """
                    UPDATE orders
                    SET status = 'REFUND_PENDING',
                        updated_at = ?
                    WHERE id = ?
                    """;
                jdbcTemplate.update(updateOrderStatusSql, nowStr, orderId);
                System.out.println("===== 部分商品已同意，订单状态更新为退款中 =====");
                System.out.println("orderId: " + orderId + ", pendingCount: " + pendingCount);
            }

            return ResponseEntity.ok(Map.of(
                "success", true,
                "refundId", refundId,
                "status", "APPROVED",
                "message", "退款已同意" + (needReturn == 1 ? "，等待用户退货" : "")
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "操作失败：" + e.getMessage()));
        }
    }

    /**
     * 拒绝退款（支持按商品明细）
     */
    @PostMapping("/{refundId}/reject")
    public ResponseEntity<?> rejectRefund(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long refundId,
            @RequestBody Map<String, Object> body) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long reviewedBy = (Long) tokenInfo.get("userId");
            Long storeId = (Long) tokenInfo.get("storeId");

            String rejectReason = body.get("rejectReason") != null ? body.get("rejectReason").toString() : null;
            if (rejectReason == null || rejectReason.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "拒绝原因不能为空"));
            }

            // 获取要拒绝的商品ID列表
            List<Long> itemIds = null;
            Object itemIdsObj = body.get("itemIds");
            if (itemIdsObj instanceof List) {
                itemIds = new ArrayList<>();
                for (Object itemId : (List<?>) itemIdsObj) {
                    itemIds.add(((Number) itemId).longValue());
                }
            }

            // 初始化时间变量（在所有SQL操作之前）
            LocalDateTime now = LocalDateTime.now();
            String nowStr = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            // 验证退款申请存在且状态为待处理
            String checkSql = "SELECT id, status, order_id FROM refund_requests WHERE id = ?";
            var refundInfo = jdbcTemplate.queryForMap(checkSql, refundId);

            String status = (String) refundInfo.get("status");
            
            // 验证该退款是否属于当前商家的店铺
            String checkStoreSql = "SELECT COUNT(*) FROM refund_items WHERE refund_request_id = ? AND store_id = ?";
            Integer itemCount = jdbcTemplate.queryForObject(checkStoreSql, Integer.class, refundId, storeId);
            if (itemCount == null || itemCount == 0) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此退款"));
            }
            
            // 允许 PENDING、PROCESSING 和 AUTO_APPROVED 状态的退款进行操作
            // AUTO_APPROVED 状态需要商家确认后才能生效
            if (!"PENDING".equals(status) && !"PROCESSING".equals(status) && !"AUTO_APPROVED".equals(status)) {
                return ResponseEntity.badRequest().body(Map.of("error", "当前退款状态不支持此操作，请刷新后重试"));
            }

            // 如果是 AUTO_APPROVED 状态，先取消自动批准，让商家可以手动处理
            if ("AUTO_APPROVED".equals(status)) {
                String cancelAutoApproveSql = """
                    UPDATE refund_requests
                    SET status = 'PENDING',
                        auto_approved = 0,
                        auto_approved_at = NULL,
                        updated_at = ?
                    WHERE id = ?
                    """;
                jdbcTemplate.update(cancelAutoApproveSql, nowStr, refundId);

                // 同时删除关联的自动批准任务
                String deleteJobSql = """
                    DELETE FROM refund_auto_approve_jobs
                    WHERE refund_request_id = ?
                    AND status = 'PENDING'
                    """;
                jdbcTemplate.update(deleteJobSql, refundId);

                System.out.println("DEBUG: 已删除退款申请 " + refundId + " 的自动批准任务，状态改回 PENDING");
            }

            // 如果退款状态是 PENDING 或 PROCESSING（商家在7天内主动处理），
            // 也需要删除自动批准任务
            if ("PENDING".equals(status) || "PROCESSING".equals(status)) {
                String deleteJobSql = """
                    DELETE FROM refund_auto_approve_jobs
                    WHERE refund_request_id = ?
                    AND status = 'PENDING'
                    """;
                int deleted = jdbcTemplate.update(deleteJobSql, refundId);
                if (deleted > 0) {
                    System.out.println("DEBUG: 已删除退款申请 " + refundId + " 的自动批准任务（商家主动处理）");
                }
            }

            Long orderId = ((Number) refundInfo.get("order_id")).longValue();

            // 更新指定的退款商品明细状态
            StringBuilder updateItemsSql = new StringBuilder("""
                UPDATE refund_items
                SET refund_status = 'REJECTED',
                    merchant_remark = ?,
                    reviewed_by = ?,
                    reviewed_at = ?,
                    updated_at = ?
                WHERE refund_request_id = ? AND store_id = ? AND refund_status = 'PENDING'
                """);

            if (itemIds != null && !itemIds.isEmpty()) {
                updateItemsSql.append(" AND id IN (");
                for (int i = 0; i < itemIds.size(); i++) {
                    if (i > 0) updateItemsSql.append(",");
                    updateItemsSql.append("?");
                }
                updateItemsSql.append(")");
                jdbcTemplate.update(updateItemsSql.toString(),
                    concatParams(new Object[]{rejectReason.trim(), reviewedBy, nowStr, nowStr, refundId, storeId}, itemIds.toArray()));
            } else {
                jdbcTemplate.update(updateItemsSql.toString(), rejectReason.trim(), reviewedBy, nowStr, nowStr, refundId, storeId);
            }

            // 检查是否所有商品都已处理
            String checkAllItemsSql = """
                SELECT COUNT(*) FROM refund_items
                WHERE refund_request_id = ? AND refund_status = 'PENDING'
                """;
            Integer pendingCount = jdbcTemplate.queryForObject(checkAllItemsSql, Integer.class, refundId);

            if (pendingCount == 0) {
                // 所有商品都已处理
                // 检查是否有批准的，如果有则更新为部分退款状态
                String checkApprovedSql = """
                    SELECT COUNT(*) FROM refund_items
                    WHERE refund_request_id = ? AND refund_status = 'APPROVED'
                    """;
                Integer approvedCount = jdbcTemplate.queryForObject(checkApprovedSql, Integer.class, refundId);

                // 根据批准/拒绝情况设置退款申请状态
                // 如果有批准的商品，状态为 COMPLETED；否则为 REJECTED
                String newStatus = (approvedCount > 0) ? "COMPLETED" : "REJECTED";

                String updateRefundSql = """
                    UPDATE refund_requests
                    SET status = ?,
                        reject_reason = ?,
                        reviewed_by = ?,
                        reviewed_at = ?,
                        updated_at = ?
                    WHERE id = ?
                    """;
                jdbcTemplate.update(updateRefundSql, newStatus, rejectReason.trim(), reviewedBy, nowStr, nowStr, refundId);
                System.out.println("===== 更新退款申请状态为 " + newStatus + " =====");
                System.out.println("refundId: " + refundId + ", approvedCount: " + approvedCount);

                // 如果有批准的退款，更新 order_merchants 表的退款状态
                if (approvedCount > 0) {
                    updateOrderMerchantRefundStatus(orderId, storeId, refundId, nowStr);

                    // 更新 order_items 表中被拒绝的商品退款状态
                    // 部分同意、部分拒绝的情况也要更新被拒绝的订单项
                    String rejectedItemIdsSql = """
                        SELECT order_item_id FROM refund_items
                        WHERE refund_request_id = ? AND refund_status = 'REJECTED'
                        """;
                    var rejectedItemIds = jdbcTemplate.queryForList(rejectedItemIdsSql, refundId);
                    
                    if (!rejectedItemIds.isEmpty()) {
                        StringBuilder updateOrderItemsSql = new StringBuilder("""
                            UPDATE order_items
                            SET refund_status = 'NONE',
                                refund_quantity = 0,
                                updated_at = ?
                            WHERE id IN (
                            """);
                        for (int i = 0; i < rejectedItemIds.size(); i++) {
                            if (i > 0) updateOrderItemsSql.append(",");
                            updateOrderItemsSql.append("?");
                        }
                        updateOrderItemsSql.append(")");

                        Object[] params = new Object[rejectedItemIds.size() + 1];
                        params[0] = nowStr;
                        for (int i = 0; i < rejectedItemIds.size(); i++) {
                            params[i + 1] = ((Number) rejectedItemIds.get(i).get("order_item_id")).longValue();
                        }
                        int updatedItems = jdbcTemplate.update(updateOrderItemsSql.toString(), params);
                        System.out.println("===== 部分同意部分拒绝，更新被拒绝的订单项状态为NONE并重置refund_quantity（可重新申请） =====");
                        System.out.println("orderId: " + orderId);
                        System.out.println("updatedItems: " + updatedItems);
                    }
                } else {
                    // 全部拒绝，更新 order_merchants 表为无退款，并检查是否需要恢复订单状态
                    updateOrderMerchantForRejected(orderId, storeId, nowStr);

                    // 更新 order_items 表中被拒绝的商品退款状态
                    // 只更新本次拒绝的退款项对应的订单项
                    String rejectedItemIdsSql = """
                        SELECT order_item_id FROM refund_items
                        WHERE refund_request_id = ? AND refund_status = 'REJECTED'
                        """;
                    var rejectedItemIds = jdbcTemplate.queryForList(rejectedItemIdsSql, refundId);
                    
                    if (!rejectedItemIds.isEmpty()) {
                        StringBuilder updateOrderItemsSql = new StringBuilder("""
                            UPDATE order_items
                            SET refund_status = 'NONE',
                                refund_quantity = 0,
                                updated_at = ?
                            WHERE id IN (
                            """);
                        for (int i = 0; i < rejectedItemIds.size(); i++) {
                            if (i > 0) updateOrderItemsSql.append(",");
                            updateOrderItemsSql.append("?");
                        }
                        updateOrderItemsSql.append(")");

                        Object[] params = new Object[rejectedItemIds.size() + 1];
                        params[0] = nowStr;
                        for (int i = 0; i < rejectedItemIds.size(); i++) {
                            params[i + 1] = ((Number) rejectedItemIds.get(i).get("order_item_id")).longValue();
                        }
                        int updatedItems = jdbcTemplate.update(updateOrderItemsSql.toString(), params);
                        System.out.println("===== 拒绝退款，更新 order_items 表为NONE并重置refund_quantity（可重新申请） =====");
                        System.out.println("orderId: " + orderId);
                        System.out.println("updatedItems: " + updatedItems);
                    }

                    checkAndUpdateOrderStatus(orderId, nowStr);
                }
            } else {
                // 还有待处理的商品，更新退款申请状态为处理中
                String updateRefundSql = """
                    UPDATE refund_requests
                    SET status = 'PROCESSING',
                        updated_at = ?
                    WHERE id = ?
                    """;
                jdbcTemplate.update(updateRefundSql, nowStr, refundId);

                // 立即更新已拒绝的退款项对应的订单项状态
                // 只更新本次拒绝的、状态为 REJECTED 的退款项对应的订单项
                String rejectedItemIdsSql = """
                    SELECT order_item_id FROM refund_items
                    WHERE refund_request_id = ? AND refund_status = 'REJECTED'
                    """;
                var rejectedItemIds = jdbcTemplate.queryForList(rejectedItemIdsSql, refundId);
                
                if (!rejectedItemIds.isEmpty()) {
                    StringBuilder updateOrderItemsSql = new StringBuilder("""
                        UPDATE order_items
                        SET refund_status = 'NONE',
                            refund_quantity = 0,
                            updated_at = ?
                        WHERE id IN (
                        """);
                    for (int i = 0; i < rejectedItemIds.size(); i++) {
                        if (i > 0) updateOrderItemsSql.append(",");
                        updateOrderItemsSql.append("?");
                    }
                    updateOrderItemsSql.append(")");

                    Object[] params = new Object[rejectedItemIds.size() + 1];
                    params[0] = nowStr;
                    for (int i = 0; i < rejectedItemIds.size(); i++) {
                        params[i + 1] = ((Number) rejectedItemIds.get(i).get("order_item_id")).longValue();
                    }
                    int updatedItems = jdbcTemplate.update(updateOrderItemsSql.toString(), params);
                    System.out.println("===== 部分商品已拒绝，更新对应订单项状态为NONE并重置refund_quantity（可重新申请） =====");
                    System.out.println("refundId: " + refundId + ", orderId: " + orderId);
                    System.out.println("updatedItems: " + updatedItems);
                }
            }

            return ResponseEntity.ok(Map.of(
                "success", true,
                "refundId", refundId,
                "status", "REJECTED",
                "message", "已拒绝退款申请"
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "操作失败：" + e.getMessage()));
        }
    }

    /**
     * 获取所有退款记录（带筛选）
     */
    @GetMapping
    public ResponseEntity<?> getAllRefunds(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            System.out.println("===== DEBUG: getAllRefunds =====");
            System.out.println("storeId: " + storeId);
            System.out.println("status filter: " + (status != null ? status : "null"));

            // 先检查该店铺是否有退款商品
            String debugStoreItemsSql = """
                SELECT id, refund_request_id, store_id, product_title, refund_status
                FROM refund_items
                WHERE store_id = ?
                """;
            var debugStoreItems = jdbcTemplate.queryForList(debugStoreItemsSql, storeId);
            System.out.println("Debug - 该店铺的退款商品: " + debugStoreItems);

            // 打印出这些退款商品对应的 refund_request_id
            System.out.println("Debug - 检查 refund_request_id 是否存在于 refund_requests 表:");
            for (var item : debugStoreItems) {
                Object refundReqId = item.get("refund_request_id");
                if (refundReqId != null) {
                    String checkSql = "SELECT id, status FROM refund_requests WHERE id = ?";
                    try {
                        var refundReq = jdbcTemplate.queryForMap(checkSql, refundReqId);
                        System.out.println("  refund_request_id=" + refundReqId + " -> EXISTS, status=" + refundReq.get("status"));
                    } catch (Exception e) {
                        System.out.println("  refund_request_id=" + refundReqId + " -> NOT EXISTS!");
                    }
                }
            }

            // 查询该店铺相关的退款申请，使用 EXISTS 子查询
            // 同时查询每个退款申请中该店铺的待审批商品数量
            StringBuilder sql = new StringBuilder("""
                SELECT DISTINCT
                    rr.id,
                    rr.order_id,
                    o.order_no,
                    rr.user_id,
                    rr.amount,
                    rr.reason,
                    rr.status,
                    rr.refund_scope,
                    rr.need_return,
                    rr.deadline,
                    rr.auto_approved,
                    rr.created_at,
                    (
                        SELECT COUNT(*)
                        FROM refund_items ri
                        WHERE ri.refund_request_id = rr.id
                        AND ri.store_id = ?
                        AND ri.refund_status = 'PENDING'
                    ) as pending_item_count
                FROM refund_requests rr
                LEFT JOIN orders o ON rr.order_id = o.id
                WHERE EXISTS (
                    SELECT 1 FROM refund_items ri
                    WHERE ri.refund_request_id = rr.id
                    AND ri.store_id = ?
                )
                """);

            if (status != null && !status.isEmpty()) {
                sql.append(" AND rr.status = '").append(status).append("'");
            }

            sql.append(" ORDER BY rr.created_at DESC LIMIT ").append(size).append(" OFFSET ").append(page * size);

            System.out.println("Debug - 执行的SQL: " + sql.toString().replace("\n", " "));
            System.out.println("Debug - 参数 storeId: " + storeId);

            // 直接查询 refund_requests 表看是否有数据
            String directQuerySql = "SELECT id, order_id, user_id, status, amount, created_at FROM refund_requests WHERE id IN (11, 12)";
            try {
                var directResults = jdbcTemplate.queryForList(directQuerySql);
                System.out.println("Debug - 直接查询 refund_requests (id=11,12): " + directResults);
            } catch (Exception e) {
                System.out.println("Debug - 直接查询失败: " + e.getMessage());
            }

            // 执行查询，传递两个 storeId 参数（一个用于子查询中的 pending_item_count，一个用于 EXISTS 子查询）
            var refunds = jdbcTemplate.queryForList(sql.toString(), storeId, storeId);

            // 获取总数
            String countSql = """
                SELECT COUNT(DISTINCT rr.id) FROM refund_requests rr
                WHERE EXISTS (
                    SELECT 1 FROM refund_items ri
                    WHERE ri.refund_request_id = rr.id
                    AND ri.store_id = ?
                )
                """;
            if (status != null && !status.isEmpty()) {
                countSql += " AND rr.status = '" + status + "'";
            }
            Integer total = jdbcTemplate.queryForObject(countSql, Integer.class, storeId);

            System.out.println("Debug - 查询到的退款数量: " + refunds.size());
            System.out.println("Debug - 退款列表: " + refunds);

            return ResponseEntity.ok(Map.of(
                "refundRequests", refunds,
                "total", total,
                "page", page,
                "size", size
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询失败：" + e.getMessage()));
        }
    }

    /**
     * 检查并更新退款申请状态
     * 根据所有退款商品的状态综合计算
     */
    private void updateRefundRequestStatus(Long refundId, Long orderId, String nowStr) {
        try {
            // 查询该退款申请的所有商品状态
            String checkItemsSql = "SELECT refund_status FROM refund_items WHERE refund_request_id = ?";
            var itemStatuses = jdbcTemplate.queryForList(checkItemsSql, refundId);

            boolean hasPending = itemStatuses.stream()
                .anyMatch(item -> "PENDING".equals(item.get("refund_status")));
            boolean hasApproved = itemStatuses.stream()
                .anyMatch(item -> "APPROVED".equals(item.get("refund_status")) ||
                                   "REFUNDED".equals(item.get("refund_status")));
            boolean hasRejected = itemStatuses.stream()
                .anyMatch(item -> "REJECTED".equals(item.get("refund_status")));

            String newStatus;
            if (hasPending) {
                newStatus = "PROCESSING";  // 还有待处理的商品
            } else if (hasApproved && hasRejected) {
                newStatus = "PROCESSING";  // 部分同意部分拒绝
            } else if (hasApproved) {
                newStatus = "APPROVED";  // 全部同意
            } else if (hasRejected) {
                newStatus = "REJECTED";  // 全部拒绝
            } else {
                newStatus = "PENDING";
            }

            // 更新退款申请状态
            String updateRefundSql = "UPDATE refund_requests SET status = ?, updated_at = ? WHERE id = ?";
            jdbcTemplate.update(updateRefundSql, newStatus, nowStr, refundId);

            System.out.println("===== 更新退款申请状态 =====");
            System.out.println("refundId: " + refundId + ", newStatus: " + newStatus);

        } catch (Exception e) {
            System.err.println("更新退款申请状态失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 检查并更新订单退款状态
     * 注意：如果存在未申请退款的商品（refund_status = 'NONE'），保持原始订单状态
     */
    private void checkAndUpdateOrderRefundStatus(Long orderId, String nowStr) {
        String itemsSql = "SELECT id, refund_status FROM order_items WHERE order_id = ?";
        var items = jdbcTemplate.queryForList(itemsSql, orderId);

        boolean allRefunded = items.stream()
            .allMatch(item -> "REFUNDED".equals(item.get("refund_status")));

        // 检查是否存在未申请退款的商品
        boolean hasNonRefundItems = items.stream()
            .anyMatch(item -> "NONE".equals(item.get("refund_status")));

        boolean partialRefunded = items.stream()
            .anyMatch(item -> "REFUNDED".equals(item.get("refund_status")) ||
                             "APPROVED".equals(item.get("refund_status")));

        if (allRefunded) {
            String updateOrderSql = "UPDATE orders SET status = 'REFUNDED', updated_at = ? WHERE id = ?";
            jdbcTemplate.update(updateOrderSql, nowStr, orderId);
            System.out.println("===== 所有商品都已退款，订单状态更新为 REFUNDED =====");
        } else if (partialRefunded && !hasNonRefundItems) {
            // 只有当所有商品都在退款中时，才更新为退款中
            String updateOrderSql = "UPDATE orders SET status = 'REFUND_PENDING', updated_at = ? WHERE id = ?";
            jdbcTemplate.update(updateOrderSql, nowStr, orderId);
            System.out.println("===== 所有商品都在退款中，订单状态更新为 REFUND_PENDING =====");
        } else if (partialRefunded && hasNonRefundItems) {
            // 部分商品退款中，但有商品没有申请退款，保持原始订单状态
            System.out.println("===== 部分商品退款中但有商品未申请退款，订单状态保持不变 =====");
            System.out.println("orderId: " + orderId + ", hasNonRefundItems: " + hasNonRefundItems);
        }
    }

    /**
     * 完成订单退款状态
     * 当商家同意退款后，立即更新订单状态为已退款
     * 注意：如果存在未申请退款的商品，保持原始订单状态
     */
    private void finalizeOrderRefundStatus(Long orderId, String nowStr) {
        try {
            // 检查是否存在未申请退款的商品
            String itemsSql = "SELECT id, refund_status FROM order_items WHERE order_id = ?";
            var items = jdbcTemplate.queryForList(itemsSql, orderId);

            boolean hasNonRefundItems = items.stream()
                .anyMatch(item -> "NONE".equals(item.get("refund_status")));

            if (hasNonRefundItems) {
                // 有商品没有申请退款，保持原始订单状态
                System.out.println("===== finalizeOrderRefundStatus: 有商品未申请退款，订单状态保持不变 =====");
                System.out.println("orderId: " + orderId);
                return;
            }

            // 验证是否所有商品都已退款或已同意退款
            boolean allRefunded = items.stream()
                .allMatch(item -> "REFUNDED".equals(item.get("refund_status")) ||
                                  "APPROVED".equals(item.get("refund_status")));

            if (!allRefunded) {
                // 不是所有商品都已退款，保持状态不变
                System.out.println("===== finalizeOrderRefundStatus: 不是所有商品都已退款，订单状态保持不变 =====");
                System.out.println("orderId: " + orderId);
                return;
            }

            // 更新订单状态为已退款
            String updateOrderSql = """
                UPDATE orders
                SET status = 'REFUNDED',
                    updated_at = ?
                WHERE id = ?
                """;
            int updated = jdbcTemplate.update(updateOrderSql, nowStr, orderId);
            System.out.println("===== finalizeOrderRefundStatus: 订单已更新为已退款 =====");
            System.out.println("orderId: " + orderId + ", updatedRows: " + updated);
        } catch (Exception e) {
            System.err.println("更新订单退款状态失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 辅助方法：合并参数数组
     */
    private Object[] concatParams(Object[] first, Object[] second) {
        Object[] result = new Object[first.length + second.length];
        System.arraycopy(first, 0, result, 0, first.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    /**
     * 更新 order_merchants 表的退款状态和金额
     * 当商家同意退款时调用
     */
    private void updateOrderMerchantRefundStatus(Long orderId, Long storeId, Long refundId, String nowStr) {
        try {
            // 计算该店铺已同意退款的商品总金额
            String calculateRefundSql = """
                SELECT COALESCE(SUM(ri.subtotal), 0)
                FROM refund_items ri
                WHERE ri.refund_request_id = ?
                  AND ri.store_id = ?
                  AND ri.refund_status = 'APPROVED'
                """;
            BigDecimal approvedAmount = jdbcTemplate.queryForObject(calculateRefundSql, BigDecimal.class, refundId, storeId);

            // 获取该店铺在订单中的商品总金额（订单原价）
            String getMerchantSubtotalSql = """
                SELECT subtotal FROM order_merchants
                WHERE order_id = ? AND store_id = ?
                """;
            BigDecimal merchantSubtotal = jdbcTemplate.queryForObject(getMerchantSubtotalSql, BigDecimal.class, orderId, storeId);

            // 判断是部分退款还是全额退款
            String refundStatus = "PARTIAL";
            boolean isFullRefund = false;
            if (merchantSubtotal != null && approvedAmount != null) {
                // 如果退款金额等于或超过商家商品总金额，视为全额退款
                if (approvedAmount.compareTo(merchantSubtotal) >= 0) {
                    refundStatus = "FULL";
                    isFullRefund = true;
                }
            }

            // 更新 order_merchants 表
            String updateMerchantSql = """
                UPDATE order_merchants
                SET refund_status = ?,
                    total_refund_amount = ?,
                    pending_refund_amount = 0,
                    updated_at = ?
                WHERE order_id = ? AND store_id = ?
                """;
            jdbcTemplate.update(updateMerchantSql, refundStatus, approvedAmount, nowStr, orderId, storeId);

            System.out.println("===== 更新 order_merchants =====");
            System.out.println("orderId: " + orderId + ", storeId: " + storeId);
            System.out.println("refundStatus: " + refundStatus + ", totalRefundAmount: " + approvedAmount);

            // 检查是否所有商家的退款都已完成（全额退款），如果是则更新订单状态
            checkAndUpdateOrderStatus(orderId, nowStr);

        } catch (Exception e) {
            System.err.println("更新 order_merchants 表失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 检查并更新订单状态
     * 当所有商家都完成退款时，将订单状态更新为已退款
     */
    private void checkAndUpdateOrderStatus(Long orderId, String nowStr) {
        try {
            // 检查该订单所有 order_merchants 的退款状态
            String checkAllRefundSql = """
                SELECT refund_status FROM order_merchants WHERE order_id = ?
                """;
            var refundStatuses = jdbcTemplate.queryForList(checkAllRefundSql, orderId);

            // 检查是否所有商家都是全额退款
            boolean allFullRefund = true;
            boolean anyRefund = false;
            for (var statusMap : refundStatuses) {
                String status = (String) statusMap.get("refund_status");
                if ("FULL".equals(status)) {
                    anyRefund = true;
                } else {
                    allFullRefund = false;
                    if ("PARTIAL".equals(status)) {
                        anyRefund = true;
                    }
                }
            }

            // 检查是否存在未申请退款的商品
            String nonRefundItemsSql = "SELECT COUNT(*) FROM order_items WHERE order_id = ? AND refund_status = 'NONE'";
            Integer nonRefundCount = jdbcTemplate.queryForObject(nonRefundItemsSql, Integer.class, orderId);
            boolean hasNonRefundItems = nonRefundCount > 0;

            // 获取当前订单状态
            String getOrderStatusSql = "SELECT status FROM orders WHERE id = ?";
            String currentStatus = jdbcTemplate.queryForObject(getOrderStatusSql, String.class, orderId);

            // 更新订单状态
            if (allFullRefund && anyRefund) {
                // 所有商家都是全额退款，更新订单为已退款
                String updateOrderSql = """
                    UPDATE orders
                    SET status = 'REFUNDED',
                        updated_at = ?
                    WHERE id = ?
                    """;
                jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                System.out.println("===== 订单已更新为已退款 =====");
                System.out.println("orderId: " + orderId);
            } else if (anyRefund && !hasNonRefundItems) {
                // 有商家部分退款，且所有商品都在退款中，更新订单为退款中
                if (!"REFUND_PENDING".equals(currentStatus)) {
                    String updateOrderSql = """
                        UPDATE orders
                        SET status = 'REFUND_PENDING',
                            updated_at = ?
                        WHERE id = ?
                        """;
                    jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                    System.out.println("===== 订单已更新为退款中 =====");
                    System.out.println("orderId: " + orderId);
                }
            } else if (anyRefund && hasNonRefundItems) {
                // 有商家部分退款，但有商品没有申请退款，保持原始订单状态
                System.out.println("===== checkAndUpdateOrderStatus: 有商家部分退款但有商品未申请退款，订单状态保持不变 =====");
                System.out.println("orderId: " + orderId + ", hasNonRefundItems: " + hasNonRefundItems);
            } else {
                // 没有退款或退款已全部取消，根据当前状态决定恢复为什么状态
                if ("REFUND_PENDING".equals(currentStatus)) {
                    // 退款被拒绝或取消，恢复订单状态
                    // 优先级：已送达 > 已发货 > 待发货

                    // 1. 检查是否有商品已送达（RECEIVED 或 DELIVERED）
                    String deliveredItemsSql = """
                        SELECT COUNT(*) FROM order_items
                        WHERE order_id = ? AND shipping_status IN ('DELIVERED', 'RECEIVED')
                        """;
                    Integer deliveredCount = jdbcTemplate.queryForObject(deliveredItemsSql, Integer.class, orderId);

                    // 2. 检查是否有商品已发货（SHIPPED）
                    String shippedItemsSql = "SELECT COUNT(*) FROM order_items WHERE order_id = ? AND shipping_status = 'SHIPPED'";
                    Integer shippedCount = jdbcTemplate.queryForObject(shippedItemsSql, Integer.class, orderId);

                    if (deliveredCount > 0) {
                        // 有商品已送达，恢复为已送达状态
                        String updateOrderSql = """
                            UPDATE orders
                            SET status = 'DELIVERED',
                                updated_at = ?
                            WHERE id = ?
                            """;
                        jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                        System.out.println("===== 订单已恢复为已送达 =====");
                        System.out.println("orderId: " + orderId);
                    } else if (shippedCount > 0) {
                        // 有商品已发货，恢复为已发货状态
                        String updateOrderSql = """
                            UPDATE orders
                            SET status = 'SHIPPED',
                                updated_at = ?
                            WHERE id = ?
                            """;
                        jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                        System.out.println("===== 订单已恢复为已发货 =====");
                        System.out.println("orderId: " + orderId);
                    } else {
                        // 没有商品发货，恢复为待发货状态
                        String updateOrderSql = """
                            UPDATE orders
                            SET status = 'PENDING_SHIPPED',
                                updated_at = ?
                            WHERE id = ?
                            """;
                        jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                        System.out.println("===== 订单已恢复为待发货 =====");
                        System.out.println("orderId: " + orderId);
                    }
                } else if ("SHIPPED".equals(currentStatus)) {
                    // 商家已经发货，保持已发货状态不变
                    System.out.println("===== 订单保持已发货状态 =====");
                    System.out.println("orderId: " + orderId);
                } else if ("DELIVERED".equals(currentStatus)) {
                    // 商品已送达，保持已送达状态不变
                    System.out.println("===== 订单保持已送达状态 =====");
                    System.out.println("orderId: " + orderId);
                } else if ("COMPLETED".equals(currentStatus)) {
                    // 订单已完成，保持已完成状态不变
                    System.out.println("===== 订单保持已完成状态 =====");
                    System.out.println("orderId: " + orderId);
                } else if ("PENDING_SHIPPED".equals(currentStatus)) {
                    // 订单是待发货，检查是否有商品正在退款中
                    // 如果有商品在退款中，保持 PENDING_SHIPPED 状态
                    String refundingItemsSql = """
                        SELECT COUNT(*) FROM order_items
                        WHERE order_id = ? AND refund_status IN ('PENDING', 'REQUESTED', 'APPROVED', 'PROCESSING')
                        """;
                    Integer refundingCount = jdbcTemplate.queryForObject(refundingItemsSql, Integer.class, orderId);

                    if (refundingCount > 0) {
                        // 有商品正在退款中，保持待发货状态
                        System.out.println("===== 订单保持待发货状态（有商品退款中） =====");
                        System.out.println("orderId: " + orderId);
                    } else {
                        // 没有商品在退款中，检查订单项的发货状态来决定是否需要更新
                        // 1. 检查是否有商品已送达（RECEIVED 或 DELIVERED）
                        String deliveredItemsSql = """
                            SELECT COUNT(*) FROM order_items
                            WHERE order_id = ? AND shipping_status IN ('DELIVERED', 'RECEIVED')
                            """;
                        Integer deliveredCount = jdbcTemplate.queryForObject(deliveredItemsSql, Integer.class, orderId);

                        // 2. 检查是否有商品已发货（SHIPPED）
                        String shippedItemsSql = "SELECT COUNT(*) FROM order_items WHERE order_id = ? AND shipping_status = 'SHIPPED'";
                        Integer shippedCount = jdbcTemplate.queryForObject(shippedItemsSql, Integer.class, orderId);

                        if (deliveredCount > 0) {
                            // 有商品已送达，更新为已送达状态
                            String updateOrderSql = """
                                UPDATE orders
                                SET status = 'DELIVERED',
                                    updated_at = ?
                                WHERE id = ?
                                """;
                            jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                            System.out.println("===== 订单已更新为已送达（PENDING_SHIPPED -> DELIVERED） =====");
                            System.out.println("orderId: " + orderId);
                        } else if (shippedCount > 0) {
                            // 有商品已发货，更新为已发货状态
                            String updateOrderSql = """
                                UPDATE orders
                                SET status = 'SHIPPED',
                                    updated_at = ?
                                WHERE id = ?
                                """;
                            jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                            System.out.println("===== 订单已更新为已发货（PENDING_SHIPPED -> SHIPPED） =====");
                            System.out.println("orderId: " + orderId);
                        } else {
                            // 没有商品发货，保持待发货状态
                            System.out.println("===== 订单保持待发货状态 =====");
                            System.out.println("orderId: " + orderId);
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("检查订单状态失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 更新 order_merchants 表为无退款状态
     * 当商家拒绝所有退款商品时调用
     */
    private void updateOrderMerchantForRejected(Long orderId, Long storeId, String nowStr) {
        try {
            String updateMerchantSql = """
                UPDATE order_merchants
                SET refund_status = 'NONE',
                    total_refund_amount = 0,
                    pending_refund_amount = 0,
                    updated_at = ?
                WHERE order_id = ? AND store_id = ?
                """;
            jdbcTemplate.update(updateMerchantSql, nowStr, orderId, storeId);

            System.out.println("===== 更新 order_merchants (拒绝退款) =====");
            System.out.println("orderId: " + orderId + ", storeId: " + storeId);
            System.out.println("refundStatus: NONE");
        } catch (Exception e) {
            System.err.println("更新 order_merchants 表失败: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
