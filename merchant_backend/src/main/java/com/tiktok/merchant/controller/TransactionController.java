package com.tiktok.merchant.controller;

import com.tiktok.merchant.config.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtil jwtUtil;

    @GetMapping
    public ResponseEntity<?> getTransactions(@RequestHeader("Authorization") String authHeader,
                                             @RequestParam(required = false) String startDate,
                                             @RequestParam(required = false) String endDate,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            // 构建查询条件，添加 store_id 过滤，只返回当前商家的流水
            StringBuilder sql = new StringBuilder("""
                SELECT
                    o.id, o.order_no, o.total_amount, o.paid_amount, o.status,
                    o.payment_method, o.created_at,
                    p.title as product_title,
                    oi.quantity, oi.unit_price, oi.total_price
                FROM orders o
                JOIN order_items oi ON o.id = oi.order_id
                JOIN products p ON oi.product_id = p.id
                WHERE oi.store_id = ?
                AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                """);

            List<Object> params = new ArrayList<>();
            params.add(storeId);

            if (startDate != null && !startDate.isEmpty()) {
                sql.append(" AND DATE(o.created_at) >= ?");
                params.add(startDate);
            }
            if (endDate != null && !endDate.isEmpty()) {
                sql.append(" AND DATE(o.created_at) <= ?");
                params.add(endDate);
            }

            sql.append(" ORDER BY o.created_at DESC LIMIT ? OFFSET ?");
            params.add(size);
            params.add(page * size);

            List<Map<String, Object>> transactions = jdbcTemplate.queryForList(sql.toString(), params.toArray());

            // 获取总记录数
            StringBuilder countSql = new StringBuilder("""
                SELECT COUNT(DISTINCT o.id)
                FROM orders o
                JOIN order_items oi ON o.id = oi.order_id
                JOIN products p ON oi.product_id = p.id
                WHERE oi.store_id = ?
                AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                """);
            
            // 只使用storeId参数，不包含分页参数
            List<Object> countParams = new ArrayList<>();
            countParams.add(storeId);

            if (startDate != null && !startDate.isEmpty()) {
                countSql.append(" AND DATE(o.created_at) >= ?");
                countParams.add(startDate);
            }
            if (endDate != null && !endDate.isEmpty()) {
                countSql.append(" AND DATE(o.created_at) <= ?");
                countParams.add(endDate);
            }

            Integer total = jdbcTemplate.queryForObject(countSql.toString(), Integer.class, countParams.toArray());

            return ResponseEntity.ok(Map.of(
                "transactions", transactions,
                "total", total,
                "page", page,
                "size", size
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询失败：" + e.getMessage()));
        }
    }

    @GetMapping("/summary")
    public ResponseEntity<?> getTransactionSummary(@RequestHeader("Authorization") String authHeader,
                                                   @RequestParam(required = false) String startDate,
                                                   @RequestParam(required = false) String endDate) {
        try {
            String token = authHeader.substring(7);
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }

            // 构建查询条件，添加 store_id 过滤
            StringBuilder whereClause = new StringBuilder("WHERE oi.store_id = ? AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')");

            List<Object> params = new ArrayList<>();
            params.add(storeId);

            if (startDate != null && !startDate.isEmpty()) {
                whereClause.append(" AND DATE(o.created_at) >= ?");
                params.add(startDate);
            }
            if (endDate != null && !endDate.isEmpty()) {
                whereClause.append(" AND DATE(o.created_at) <= ?");
                params.add(endDate);
            }

            // 查询总销售额、订单数、平均客单价
            String summarySql = """
                SELECT
                    COALESCE(SUM(oi.total_price), 0) as total_sales,
                    COUNT(DISTINCT o.id) as order_count,
                    COALESCE(AVG(oi.total_price), 0) as avg_order_value
                FROM orders o
                JOIN order_items oi ON o.id = oi.order_id
                JOIN products p ON oi.product_id = p.id
                """ + whereClause.toString();

            Map<String, Object> summary = jdbcTemplate.queryForMap(summarySql, params.toArray());

            return ResponseEntity.ok(summary);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body(Map.of("error", "查询失败：" + e.getMessage()));
        }
    }
}