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
import java.util.stream.Collectors;

/**
 * 商家后台订单管理控制器
 * 支持查看商家订单、处理发货等功能
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtil jwtUtil;

    // 物流公司列表
    private static final List<String> TRACKING_COMPANIES = Arrays.asList(
        "顺丰速运", "中国邮政", "圆通快递", "中通快递",
        "申通快递", "韵达速递", "京东物流", "菜鸟裹裹", "德邦物流", "其他"
    );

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
     * 获取商家订单列表
     * GET /api/orders?status=SHIPPED&page=0&size=10
     */
    @GetMapping
    public ResponseEntity<?> getOrders(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            // 构建查询SQL
            StringBuilder countSql = new StringBuilder("""
                SELECT COUNT(DISTINCT o.id)
                FROM orders o
                INNER JOIN order_items oi ON o.id = oi.order_id
                WHERE oi.store_id = ?
                """);

            StringBuilder querySql = new StringBuilder("""
                SELECT DISTINCT
                    o.id as order_id,
                    o.order_no,
                    o.user_id,
                    o.total_amount,
                    o.paid_amount,
                    o.status as order_status,
                    o.shipping_recipient,
                    o.shipping_phone,
                    o.shipping_address_text,
                    o.created_at,
                    o.updated_at
                FROM orders o
                INNER JOIN order_items oi ON o.id = oi.order_id
                WHERE oi.store_id = ?
                """);

            List<Object> params = new ArrayList<>();
            params.add(storeId);

            // 添加状态筛选条件（根据订单项的发货状态）
            if (status != null && !status.isEmpty()) {
                // 如果是按发货状态筛选，使用子查询
                if ("PENDING".equals(status)) {
                    countSql.append(" AND oi.shipping_status = 'PENDING'");
                    querySql.append(" AND oi.shipping_status = 'PENDING'");
                } else if ("SHIPPED".equals(status)) {
                    countSql.append(" AND oi.shipping_status = 'SHIPPED'");
                    querySql.append(" AND oi.shipping_status = 'SHIPPED'");
                } else if ("DELIVERED".equals(status)) {
                    countSql.append(" AND oi.shipping_status = 'DELIVERED'");
                    querySql.append(" AND oi.shipping_status = 'DELIVERED'");
                }
            }

            // 日期筛选
            if (startDate != null && !startDate.isEmpty()) {
                countSql.append(" AND DATE(o.created_at) >= ?");
                querySql.append(" AND DATE(o.created_at) >= ?");
                params.add(startDate);
            }
            if (endDate != null && !endDate.isEmpty()) {
                countSql.append(" AND DATE(o.created_at) <= ?");
                querySql.append(" AND DATE(o.created_at) <= ?");
                params.add(endDate);
            }

            // 排除已取消和已退款的订单
            countSql.append(" AND o.status NOT IN ('CANCELLED', 'REFUNDED')");
            querySql.append(" AND o.status NOT IN ('CANCELLED', 'REFUNDED')");

            // 获取总数
            Integer total = jdbcTemplate.queryForObject(countSql.toString(), Integer.class, params.toArray());
            if (total == null) total = 0;

            // 添加排序和分页
            querySql.append(" ORDER BY o.created_at DESC LIMIT ? OFFSET ?");
            params.add(size);
            params.add(page * size);

            var orders = jdbcTemplate.queryForList(querySql.toString(), params.toArray());

            // 获取每个订单的商家商品信息
            List<Map<String, Object>> resultOrders = new ArrayList<>();
            for (Map<String, Object> order : orders) {
                Long orderId = ((Number) order.get("order_id")).longValue();

                // 获取该订单中当前商家的商品
                String itemsSql = """
                    SELECT
                        oi.id as item_id,
                        oi.product_id,
                        oi.product_title,
                        oi.product_image,
                        oi.sku_attrs,
                        oi.quantity,
                        oi.unit_price,
                        oi.total_price,
                        oi.shipping_status,
                        oi.tracking_company,
                        oi.tracking_number,
                        oi.shipped_at,
                        oi.refund_status
                    FROM order_items oi
                    WHERE oi.order_id = ? AND oi.store_id = ?
                    """;
                var items = jdbcTemplate.queryForList(itemsSql, orderId, storeId);

                // 计算该商家商品的小计金额
                BigDecimal storeSubtotal = BigDecimal.ZERO;
                int totalQuantity = 0;
                for (Map<String, Object> item : items) {
                    storeSubtotal = storeSubtotal.add(new BigDecimal(item.get("total_price").toString()));
                    totalQuantity += ((Number) item.get("quantity")).intValue();
                }

                // 检查是否有退款（退款中或已同意退款的状态）
                boolean hasRefund = false;
                for (Map<String, Object> item : items) {
                    String refundStatus = (String) item.get("refund_status");
                    if (refundStatus != null && !"NONE".equals(refundStatus) && !"REJECTED".equals(refundStatus)) {
                        hasRefund = true;
                        break;
                    }
                }

                Map<String, Object> orderWithItems = new LinkedHashMap<>(order);
                orderWithItems.put("items", items);
                orderWithItems.put("store_subtotal", storeSubtotal.toString());
                orderWithItems.put("total_quantity", totalQuantity);
                orderWithItems.put("has_refund", hasRefund);
                resultOrders.add(orderWithItems);
            }

            return ResponseEntity.ok(Map.of(
                "orders", resultOrders,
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
     * 获取订单详情
     * GET /api/orders/{orderId}
     */
    @GetMapping("/{orderId}")
    public ResponseEntity<?> getOrderDetail(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long orderId) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            // 查询订单基本信息
            String orderSql = """
                SELECT
                    o.id as order_id,
                    o.order_no,
                    o.user_id,
                    o.total_amount,
                    o.paid_amount,
                    o.status,
                    o.payment_method,
                    o.shipping_recipient,
                    o.shipping_phone,
                    o.shipping_address_text,
                    o.shipping_postal_code,
                    o.remark,
                    o.created_at,
                    o.updated_at
                FROM orders o
                WHERE o.id = ?
                """;
            var orders = jdbcTemplate.queryForList(orderSql, orderId);

            if (orders.isEmpty()) {
                return ResponseEntity.status(404).body(Map.of("error", "订单不存在"));
            }

            Map<String, Object> order = (Map<String, Object>) orders.get(0);

            // 验证该订单是否有当前商家的商品
            String checkStoreSql = """
                SELECT COUNT(*) FROM order_items WHERE order_id = ? AND store_id = ?
                """;
            Integer itemCount = jdbcTemplate.queryForObject(checkStoreSql, Integer.class, orderId, storeId);
            if (itemCount == null || itemCount == 0) {
                return ResponseEntity.status(403).body(Map.of("error", "无权查看此订单"));
            }

            // 获取当前商家的订单项
            String itemsSql = """
                SELECT
                    oi.id as item_id,
                    oi.product_id,
                    oi.product_title,
                    oi.product_image,
                    oi.sku_attrs,
                    oi.quantity,
                    oi.unit_price,
                    oi.total_price,
                    oi.shipping_status,
                    oi.tracking_company,
                    oi.tracking_number,
                    oi.shipped_at,
                    oi.delivered_at,
                    oi.refund_status,
                    oi.refund_request_id
                FROM order_items oi
                WHERE oi.order_id = ? AND oi.store_id = ?
                ORDER BY oi.id
                """;
            var items = jdbcTemplate.queryForList(itemsSql, orderId, storeId);

            // 计算商家商品小计
            BigDecimal storeSubtotal = BigDecimal.ZERO;
            for (Map<String, Object> item : items) {
                storeSubtotal = storeSubtotal.add(new BigDecimal(item.get("total_price").toString()));
            }

            // 获取该订单涉及的商家列表
            String merchantsSql = """
                SELECT DISTINCT
                    om.store_id,
                    s.name as store_name,
                    om.subtotal,
                    om.status as merchant_status
                FROM order_merchants om
                LEFT JOIN stores s ON s.id = om.store_id
                WHERE om.order_id = ?
                """;
            var merchants = jdbcTemplate.queryForList(merchantsSql, orderId);

            Map<String, Object> result = new LinkedHashMap<>(order);
            result.put("items", items);
            result.put("store_subtotal", storeSubtotal.toString());
            result.put("merchants", merchants);

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询失败：" + e.getMessage()));
        }
    }

    /**
     * 发货接口
     * POST /api/orders/{orderItemId}/ship
     */
    @PostMapping("/{orderItemId}/ship")
    public ResponseEntity<?> shipOrderItem(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long orderItemId,
            @RequestBody Map<String, Object> request) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            // 获取参数
            String trackingCompany = (String) request.get("trackingCompany");
            String trackingNumber = (String) request.get("trackingNumber");
            String remark = (String) request.get("remark");

            if (trackingCompany == null || trackingCompany.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "请选择物流公司"));
            }
            if (trackingNumber == null || trackingNumber.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "请输入物流单号"));
            }

            // 验证订单项存在且属于当前商家
            String checkItemSql = """
                SELECT oi.*, o.shipping_recipient, o.shipping_phone, o.shipping_address_text,
                       o.shipping_postal_code, o.order_no
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.id = ? AND oi.store_id = ?
                """;
            var items = jdbcTemplate.queryForList(checkItemSql, orderItemId, storeId);

            if (items.isEmpty()) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此订单项或订单项不存在"));
            }

            Map<String, Object> item = (Map<String, Object>) items.get(0);
            String shippingStatus = (String) item.get("shipping_status");
            String refundStatus = (String) item.get("refund_status");

            // 检查发货状态
            if ("SHIPPED".equals(shippingStatus) || "DELIVERED".equals(shippingStatus)) {
                return ResponseEntity.badRequest().body(Map.of("error", "该商品已发货，无法重复发货"));
            }

            // 检查退款状态 - 只有退款中或已同意退款的不允许发货，退款被拒绝的可以发货
            if (refundStatus != null && !"NONE".equals(refundStatus) && !"REJECTED".equals(refundStatus)) {
                return ResponseEntity.badRequest().body(Map.of("error", "该商品有退款申请，请先处理退款"));
            }

            Long orderId = ((Number) item.get("order_id")).longValue();
            String orderNo = (String) item.get("order_no");

            LocalDateTime now = LocalDateTime.now();
            String nowStr = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            // 更新订单项的发货状态
            String updateItemSql = """
                UPDATE order_items
                SET shipping_status = 'SHIPPED',
                    tracking_company = ?,
                    tracking_number = ?,
                    shipped_at = ?,
                    updated_at = ?
                WHERE id = ? AND store_id = ?
                """;
            jdbcTemplate.update(updateItemSql, trackingCompany, trackingNumber, nowStr, nowStr, orderItemId, storeId);

            // 创建发货记录
            String insertShipmentSql = """
                INSERT INTO shipments
                (order_id, order_item_id, store_id, shipping_status,
                 tracking_company, tracking_number,
                 recipient_name, recipient_phone, recipient_address,
                 remark, created_at, updated_at)
                VALUES (?, ?, ?, 'SHIPPED', ?, ?, ?, ?, ?, ?, ?, ?)
                """;
            jdbcTemplate.update(insertShipmentSql,
                orderId, orderItemId, storeId,
                trackingCompany, trackingNumber,
                item.get("shipping_recipient"),
                item.get("shipping_phone"),
                item.get("shipping_address_text"),
                remark, nowStr, nowStr);

            // 检查订单中是否所有商品都已发货，更新订单状态（退款中或已同意退款的不计入待发货）
            String checkAllShippedSql = """
                SELECT COUNT(*) FROM order_items
                WHERE order_id = ? AND shipping_status NOT IN ('SHIPPED', 'DELIVERED', 'RECEIVED')
                AND (refund_status IS NULL OR refund_status = 'NONE' OR refund_status = 'REJECTED')
                """;
            Integer pendingCount = jdbcTemplate.queryForObject(checkAllShippedSql, Integer.class, orderId);

            if (pendingCount != null && pendingCount == 0) {
                // 所有商品都已发货，更新订单状态
                String updateOrderSql = """
                    UPDATE orders SET status = 'SHIPPED', updated_at = ? WHERE id = ?
                    """;
                jdbcTemplate.update(updateOrderSql, nowStr, orderId);
            }

            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "发货成功",
                "orderNo", orderNo,
                "trackingCompany", trackingCompany,
                "trackingNumber", trackingNumber,
                "shippedAt", nowStr
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "发货失败：" + e.getMessage()));
        }
    }

    /**
     * 确认送达（商家/管理员操作）
     * 将订单项 shipping_status 从 SHIPPED 更新为 DELIVERED
     * POST /api/orders/items/{orderItemId}/confirm-delivered
     */
    @PostMapping("/items/{orderItemId}/confirm-delivered")
    public ResponseEntity<?> confirmDelivered(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long orderItemId) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            String checkItemSql = """
                SELECT oi.*, o.order_no
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.id = ? AND oi.store_id = ?
                """;
            var items = jdbcTemplate.queryForList(checkItemSql, orderItemId, storeId);
            if (items.isEmpty()) {
                return ResponseEntity.status(403).body(Map.of("error", "无权操作此订单项或订单项不存在"));
            }

            Map<String, Object> item = (Map<String, Object>) items.get(0);
            String shippingStatus = (String) item.get("shipping_status");
            String orderNo = (String) item.get("order_no");
            Long orderId = ((Number) item.get("order_id")).longValue();

            if (!"SHIPPED".equals(shippingStatus)) {
                return ResponseEntity.badRequest().body(Map.of("error", "仅已发货商品可确认送达"));
            }

            LocalDateTime now = LocalDateTime.now();
            String nowStr = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            String updateItemSql = """
                UPDATE order_items
                SET shipping_status = 'DELIVERED',
                    delivered_at = ?,
                    updated_at = ?
                WHERE id = ? AND store_id = ?
                """;
            jdbcTemplate.update(updateItemSql, nowStr, nowStr, orderItemId, storeId);

            // 同步更新 shipments 表（若存在该订单项的发货记录）
            String updateShipmentSql = """
                UPDATE shipments
                SET shipping_status = 'DELIVERED',
                    updated_at = ?
                WHERE order_item_id = ? AND store_id = ?
                """;
            jdbcTemplate.update(updateShipmentSql, nowStr, orderItemId, storeId);

            // 若该订单下本店所有可计入的商品都已送达/收货，则更新 orders.status 为 DELIVERED
            String checkAllDeliveredSql = """
                SELECT COUNT(*) FROM order_items
                WHERE order_id = ? AND store_id = ?
                  AND shipping_status NOT IN ('DELIVERED', 'RECEIVED')
                  AND (refund_status IS NULL OR refund_status = 'NONE' OR refund_status = 'REJECTED')
                """;
            Integer pendingCount = jdbcTemplate.queryForObject(checkAllDeliveredSql, Integer.class, orderId, storeId);
            if (pendingCount != null && pendingCount == 0) {
                String updateOrderSql = """
                    UPDATE orders SET status = 'DELIVERED', updated_at = ? WHERE id = ?
                    """;
                jdbcTemplate.update(updateOrderSql, nowStr, orderId);
            }

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "确认送达成功",
                    "orderNo", orderNo,
                    "orderItemId", orderItemId,
                    "deliveredAt", nowStr
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "确认送达失败：" + e.getMessage()));
        }
    }

    /**
     * 批量确认送达接口
     * POST /api/orders/batch-confirm-delivered
     */
    @PostMapping("/batch-confirm-delivered")
    public ResponseEntity<?> batchConfirmDelivered(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, Object> request) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            // 获取批量确认送达的订单项ID列表
            List<Long> itemIds = null;
            Object itemIdsObj = request.get("itemIds");

            if (itemIdsObj instanceof List) {
                itemIds = ((List<?>) itemIdsObj).stream()
                    .map(id -> ((Number) id).longValue())
                    .collect(Collectors.toList());
            }

            if (itemIds == null || itemIds.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "请选择要确认送达的商品"));
            }

            List<Map<String, Object>> successItems = new ArrayList<>();
            List<Map<String, Object>> failedItems = new ArrayList<>();

            LocalDateTime now = LocalDateTime.now();
            String nowStr = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            for (Long orderItemId : itemIds) {
                try {
                    String checkItemSql = """
                        SELECT oi.*, o.order_no, o.id as order_id
                        FROM order_items oi
                        JOIN orders o ON o.id = oi.order_id
                        WHERE oi.id = ? AND oi.store_id = ?
                        """;
                    List<Map<String, Object>> items = jdbcTemplate.queryForList(checkItemSql, orderItemId, storeId);

                    if (items.isEmpty()) {
                        failedItems.add(Map.of("orderItemId", orderItemId, "error", "无权操作此订单项或订单项不存在"));
                        continue;
                    }

                    Map<String, Object> item = items.get(0);
                    String shippingStatus = (String) item.get("shipping_status");
                    String orderNo = (String) item.get("order_no");
                    Long orderId = ((Number) item.get("order_id")).longValue();

                    if (!"SHIPPED".equals(shippingStatus)) {
                        failedItems.add(Map.of("orderItemId", orderItemId, "error", "仅已发货商品可确认送达"));
                        continue;
                    }

                    // 更新订单项为已送达
                    String updateItemSql = """
                        UPDATE order_items
                        SET shipping_status = 'DELIVERED',
                            delivered_at = ?,
                            updated_at = ?
                        WHERE id = ? AND store_id = ?
                        """;
                    jdbcTemplate.update(updateItemSql, nowStr, nowStr, orderItemId, storeId);

                    // 同步更新 shipments 表
                    String updateShipmentSql = """
                        UPDATE shipments
                        SET shipping_status = 'DELIVERED',
                            updated_at = ?
                        WHERE order_item_id = ? AND store_id = ?
                        """;
                    jdbcTemplate.update(updateShipmentSql, nowStr, orderItemId, storeId);

                    successItems.add(Map.of(
                        "orderItemId", orderItemId,
                        "orderNo", orderNo,
                        "deliveredAt", nowStr
                    ));

                    // 检查该订单是否所有商品都已送达/收货
                    String checkAllDeliveredSql = """
                        SELECT COUNT(*) FROM order_items
                        WHERE order_id = ? AND store_id = ?
                          AND shipping_status NOT IN ('DELIVERED', 'RECEIVED')
                          AND (refund_status IS NULL OR refund_status = 'NONE' OR refund_status = 'REJECTED')
                        """;
                    Integer pendingCount = jdbcTemplate.queryForObject(checkAllDeliveredSql, Integer.class, orderId, storeId);
                    if (pendingCount != null && pendingCount == 0) {
                        String updateOrderSql = """
                            UPDATE orders SET status = 'DELIVERED', updated_at = ? WHERE id = ?
                            """;
                        jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                    }

                } catch (Exception e) {
                    failedItems.add(Map.of("orderItemId", orderItemId, "error", e.getMessage()));
                }
            }

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "批量确认送达完成",
                    "successCount", successItems.size(),
                    "failedCount", failedItems.size(),
                    "successItems", successItems,
                    "failedItems", failedItems
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "批量确认送达失败：" + e.getMessage()));
        }
    }

    /**
     * 批量发货接口
     * POST /api/orders/batch-ship
     */
    @PostMapping("/batch-ship")
    public ResponseEntity<?> batchShip(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody Map<String, Object> request) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            // 获取批量发货的订单项列表 - 支持新格式(itemIds)和旧格式(items)
            List<Long> itemIds = null;
            List<Map<String, Object>> itemsToShip = null;
            
            Object itemIdsObj = request.get("itemIds");
            Object itemsObj = request.get("items");
            
            if (itemIdsObj instanceof List) {
                // 新格式：itemIds 为 ID 数组
                itemIds = ((List<?>) itemIdsObj).stream()
                    .map(id -> ((Number) id).longValue())
                    .collect(Collectors.toList());
            } else if (itemsObj instanceof List) {
                // 旧格式：items 为对象数组
                itemsToShip = (List<Map<String, Object>>) itemsObj;
            }
            
            if ((itemIds == null || itemIds.isEmpty()) && (itemsToShip == null || itemsToShip.isEmpty())) {
                return ResponseEntity.badRequest().body(Map.of("error", "请选择要发货的商品"));
            }

            // 获取统一的物流信息（必填）
            String trackingCompany = (String) request.get("trackingCompany");
            String trackingNumber = (String) request.get("trackingNumber");
            String remark = (String) request.get("remark");

            List<Map<String, Object>> successItems = new ArrayList<>();
            List<Map<String, Object>> failedItems = new ArrayList<>();

            LocalDateTime now = LocalDateTime.now();
            String nowStr = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            // 遍历处理每个订单项
            List<Long> allItemIds = new ArrayList<>();
            if (itemIds != null) {
                allItemIds.addAll(itemIds);
            }
            if (itemsToShip != null) {
                for (Map<String, Object> itemData : itemsToShip) {
                    Long id = ((Number) itemData.get("orderItemId")).longValue();
                    allItemIds.add(id);
                }
            }

            for (Long orderItemId : allItemIds) {
                try {
                    // 验证订单项存在且属于当前商家
                    String checkItemSql = """
                        SELECT oi.*, o.shipping_recipient, o.shipping_phone, o.shipping_address_text,
                               o.shipping_postal_code, o.order_no
                        FROM order_items oi
                        JOIN orders o ON o.id = oi.order_id
                        WHERE oi.id = ? AND oi.store_id = ?
                        """;
                    List<Map<String, Object>> items = jdbcTemplate.queryForList(checkItemSql, orderItemId, storeId);

                    if (items.isEmpty()) {
                        failedItems.add(Map.of("orderItemId", orderItemId, "error", "无权操作此订单项或订单项不存在"));
                        continue;
                    }

                    Map<String, Object> item = items.get(0);
                    String shippingStatus = (String) item.get("shipping_status");
                    String refundStatus = (String) item.get("refund_status");

                    // 检查发货状态
                    if ("SHIPPED".equals(shippingStatus) || "DELIVERED".equals(shippingStatus)) {
                        failedItems.add(Map.of("orderItemId", orderItemId, "error", "该商品已发货，无法重复发货"));
                        continue;
                    }

                    // 检查退款状态
                    if (refundStatus != null && !"NONE".equals(refundStatus) && !"REJECTED".equals(refundStatus)) {
                        failedItems.add(Map.of("orderItemId", orderItemId, "error", "该商品有退款申请，请先处理退款"));
                        continue;
                    }

                    // 检查物流信息
                    if (trackingCompany == null || trackingCompany.trim().isEmpty()) {
                        failedItems.add(Map.of("orderItemId", orderItemId, "error", "请选择物流公司"));
                        continue;
                    }
                    if (trackingNumber == null || trackingNumber.trim().isEmpty()) {
                        failedItems.add(Map.of("orderItemId", orderItemId, "error", "请输入物流单号"));
                        continue;
                    }

                    Long orderId = ((Number) item.get("order_id")).longValue();
                    String orderNo = (String) item.get("order_no");

                    // 更新订单项的发货状态
                    String updateItemSql = """
                        UPDATE order_items
                        SET shipping_status = 'SHIPPED',
                            tracking_company = ?,
                            tracking_number = ?,
                            shipped_at = ?,
                            updated_at = ?
                        WHERE id = ? AND store_id = ?
                        """;
                    jdbcTemplate.update(updateItemSql, trackingCompany, trackingNumber, nowStr, nowStr, orderItemId, storeId);

                    // 创建发货记录
                    String insertShipmentSql = """
                        INSERT INTO shipments
                        (order_id, order_item_id, store_id, shipping_status,
                         tracking_company, tracking_number,
                         recipient_name, recipient_phone, recipient_address,
                         remark, created_at, updated_at)
                        VALUES (?, ?, ?, 'SHIPPED', ?, ?, ?, ?, ?, ?, ?, ?)
                        """;
                    jdbcTemplate.update(insertShipmentSql,
                        orderId, orderItemId, storeId,
                        trackingCompany, trackingNumber,
                        item.get("shipping_recipient"),
                        item.get("shipping_phone"),
                        item.get("shipping_address_text"),
                        remark, nowStr, nowStr);

                    // 检查订单中是否所有商品都已发货
                    String checkAllShippedSql = """
                        SELECT COUNT(*) FROM order_items
                        WHERE order_id = ? AND shipping_status NOT IN ('SHIPPED', 'DELIVERED', 'RECEIVED')
                        AND (refund_status IS NULL OR refund_status = 'NONE' OR refund_status = 'REJECTED')
                        """;
                    Integer pendingCount = jdbcTemplate.queryForObject(checkAllShippedSql, Integer.class, orderId);

                    if (pendingCount != null && pendingCount == 0) {
                        String updateOrderSql = """
                            UPDATE orders SET status = 'SHIPPED', updated_at = ? WHERE id = ?
                            """;
                        jdbcTemplate.update(updateOrderSql, nowStr, orderId);
                    }

                    successItems.add(Map.of(
                        "orderItemId", orderItemId,
                        "orderNo", orderNo,
                        "trackingCompany", trackingCompany,
                        "trackingNumber", trackingNumber,
                        "shippedAt", nowStr
                    ));

                } catch (Exception e) {
                    failedItems.add(Map.of("orderItemId", orderItemId, "error", e.getMessage()));
                }
            }

            // 返回批量发货结果
            Map<String, Object> result = new HashMap<>();
            result.put("success", !successItems.isEmpty());
            result.put("message", String.format("批量发货完成：成功 %d 件，失败 %d 件", successItems.size(), failedItems.size()));
            result.put("successCount", successItems.size());
            result.put("failedCount", failedItems.size());
            result.put("successItems", successItems);
            result.put("failedItems", failedItems);

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "批量发货失败：" + e.getMessage()));
        }
    }

    /**
     * 获取物流公司列表
     * GET /api/orders/tracking-companies
     */
    @GetMapping("/tracking-companies")
    public ResponseEntity<?> getTrackingCompanies() {
        return ResponseEntity.ok(Map.of(
            "companies", TRACKING_COMPANIES
        ));
    }

    /**
     * 获取订单统计信息
     * GET /api/orders/stats
     */
    @GetMapping("/stats")
    public ResponseEntity<?> getOrderStats(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        try {
            if (authHeader == null) {
                return ResponseEntity.status(401).body(Map.of("error", "未授权，请先登录"));
            }

            Map<String, Object> tokenInfo = validateToken(authHeader);
            if (tokenInfo == null) {
                return ResponseEntity.status(401).body(Map.of("error", "Token无效或已过期"));
            }

            Long storeId = (Long) tokenInfo.get("storeId");

            StringBuilder baseSql = new StringBuilder("""
                SELECT
                    COUNT(DISTINCT oi.order_id) as order_count,
                    COUNT(oi.id) as item_count,
                    COALESCE(SUM(oi.total_price), 0) as total_amount
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.store_id = ?
                AND o.status NOT IN ('CANCELLED', 'REFUNDED')
                """);

            List<Object> params = new ArrayList<>();
            params.add(storeId);

            if (startDate != null && !startDate.isEmpty()) {
                baseSql.append(" AND DATE(o.created_at) >= ?");
                params.add(startDate);
            }
            if (endDate != null && !endDate.isEmpty()) {
                baseSql.append(" AND DATE(o.created_at) <= ?");
                params.add(endDate);
            }

            var stats = jdbcTemplate.queryForList(baseSql.toString(), params.toArray());

            // 待发货数量
            String pendingSql = """
                SELECT COUNT(*) FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.store_id = ?
                AND oi.shipping_status = 'PENDING'
                AND (oi.refund_status IS NULL OR oi.refund_status = 'NONE' OR oi.refund_status = 'REJECTED')
                AND o.status NOT IN ('CANCELLED', 'REFUNDED')
                """;
            Integer pendingCount = jdbcTemplate.queryForObject(pendingSql, Integer.class, storeId);

            Map<String, Object> result = new LinkedHashMap<>();
            if (!stats.isEmpty()) {
                result.put("orderCount", stats.get(0).get("order_count"));
                result.put("itemCount", stats.get(0).get("item_count"));
                result.put("totalAmount", stats.get(0).get("total_amount"));
            } else {
                result.put("orderCount", 0);
                result.put("itemCount", 0);
                result.put("totalAmount", "0.00");
            }
            result.put("pendingShipCount", pendingCount != null ? pendingCount : 0);

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询统计失败：" + e.getMessage()));
        }
    }

    /**
     * 获取商家所有订单项（简单列表，用于快速查看）
     * GET /api/orders/items?status=PENDING
     */
    @GetMapping("/items")
    public ResponseEntity<?> getOrderItems(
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

            StringBuilder countSql = new StringBuilder("""
                SELECT COUNT(*)
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.store_id = ?
                AND o.status NOT IN ('CANCELLED', 'REFUNDED')
                """);
            List<Object> countParams = new ArrayList<>();
            countParams.add(storeId);

            StringBuilder querySql = new StringBuilder("""
                SELECT
                    oi.id as item_id,
                    oi.order_id,
                    o.order_no,
                    oi.product_id,
                    oi.product_title,
                    oi.product_image,
                    oi.sku_attrs,
                    oi.quantity,
                    oi.unit_price,
                    oi.total_price,
                    oi.shipping_status,
                    oi.tracking_company,
                    oi.tracking_number,
                    oi.shipped_at,
                    oi.refund_status,
                    o.user_id,
                    o.created_at
                FROM order_items oi
                JOIN orders o ON o.id = oi.order_id
                WHERE oi.store_id = ?
                AND o.status NOT IN ('CANCELLED', 'REFUNDED')
                """);
            List<Object> queryParams = new ArrayList<>();
            queryParams.add(storeId);

            // 发货状态筛选
            if (status != null && !status.isEmpty()) {
                countSql.append(" AND oi.shipping_status = ?");
                querySql.append(" AND oi.shipping_status = ?");
                countParams.add(status);
                queryParams.add(status);
            }

            // 排除退款中或已同意退款的商品，只统计无退款或退款被拒绝的商品
            countSql.append(" AND (oi.refund_status IS NULL OR oi.refund_status = 'NONE' OR oi.refund_status = 'REJECTED')");
            querySql.append(" AND (oi.refund_status IS NULL OR oi.refund_status = 'NONE' OR oi.refund_status = 'REJECTED')");

            Integer total = jdbcTemplate.queryForObject(countSql.toString(), Integer.class, countParams.toArray());
            if (total == null) total = 0;

            querySql.append(" ORDER BY o.created_at DESC LIMIT ? OFFSET ?");
            queryParams.add(size);
            queryParams.add(page * size);

            var items = jdbcTemplate.queryForList(querySql.toString(), queryParams.toArray());

            return ResponseEntity.ok(Map.of(
                "items", items,
                "total", total,
                "page", page,
                "size", size
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询失败：" + e.getMessage()));
        }
    }
}
