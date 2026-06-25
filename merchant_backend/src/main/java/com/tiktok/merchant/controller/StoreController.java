package com.tiktok.merchant.controller;

import com.tiktok.merchant.config.JwtUtil;
import com.tiktok.merchant.entity.Stores;
import com.tiktok.merchant.entity.ActivityLog;
import com.tiktok.merchant.repository.StoreRepository;
import com.tiktok.merchant.repository.ActivityLogRepository;
import com.tiktok.merchant.service.OssService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.util.stream.Collectors;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/store")
public class StoreController {

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private OssService ossService;

    @PersistenceContext
    private EntityManager entityManager;

    @Value("${oss.endpoint}")
    private String ossEndpoint;

    @Value("${oss.bucket-name}")
    private String bucketName;

    @Value("${oss.access-key-id}")
    private String accessKeyId;

    @Value("${oss.access-key-secret}")
    private String accessKeySecret;

    @GetMapping
    public ResponseEntity<?> getStore(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            // 处理OSS图片URL，生成签名URL
            Map<String, Object> response = new HashMap<>();
            response.put("id", store.getId());
            response.put("name", store.getName());
            response.put("status", store.getStatus());
            response.put("createdAt", store.getCreatedAt());

            // 新增字段
            response.put("logoUrl", ossService.generatePresignedUrl(store.getLogoUrl()));
            response.put("bannerUrl", ossService.generatePresignedUrl(store.getBannerUrl()));
            response.put("licenseUrl", ossService.generatePresignedUrl(store.getLicenseUrl()));
            response.put("contactPhone", store.getContactPhone());
            response.put("contactEmail", store.getContactEmail());
            response.put("address", store.getAddress());
            response.put("description", store.getDescription());

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }
    }

    @PutMapping
    public ResponseEntity<?> updateStore(@RequestHeader("Authorization") String authHeader,
                                         @RequestBody Map<String, String> body) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            // 更新店铺名称
            String newName = body.get("name");
            if (newName != null && !newName.trim().isEmpty()) {
                store.setName(newName.trim());
            }

            // 更新联系电话
            String contactPhone = body.get("contactPhone");
            if (contactPhone != null) {
                store.setContactPhone(contactPhone.trim());
            }

            // 更新联系邮箱
            String contactEmail = body.get("contactEmail");
            if (contactEmail != null) {
                store.setContactEmail(contactEmail.trim());
            }

            // 更新店铺地址
            String address = body.get("address");
            if (address != null) {
                store.setAddress(address.trim());
            }

            // 更新店铺描述
            String description = body.get("description");
            if (description != null) {
                store.setDescription(description.trim());
            }

            // 设置更新时间
            store.setUpdatedAt(java.time.LocalDateTime.now());
            storeRepository.save(store);

            // 记录活动
            logActivity(userId, storeId, "UPDATE_STORE", "更新了店铺信息");

            // 处理OSS图片URL，生成签名URL
            Map<String, Object> response = new HashMap<>();
            response.put("id", store.getId());
            response.put("name", store.getName());
            response.put("status", store.getStatus());
            response.put("logoUrl", ossService.generatePresignedUrl(store.getLogoUrl()));
            response.put("bannerUrl", ossService.generatePresignedUrl(store.getBannerUrl()));
            response.put("licenseUrl", ossService.generatePresignedUrl(store.getLicenseUrl()));
            response.put("contactPhone", store.getContactPhone());
            response.put("contactEmail", store.getContactEmail());
            response.put("address", store.getAddress());
            response.put("description", store.getDescription());
            response.put("message", "店铺信息更新成功");

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }
    }

    /**
     * 上传店铺头像
     */
    @PostMapping("/upload-logo")
    public ResponseEntity<?> uploadLogo(@RequestHeader("Authorization") String authHeader,
                                       @RequestParam("logo") MultipartFile file) {
        try {
            System.out.println("Upload logo request received. Auth header: " + authHeader);
            String token = authHeader.substring(7);
            System.out.println("Token extracted: " + token.substring(0, Math.min(20, token.length())) + "...");
            Long userId = jwtUtil.getUserIdFromToken(token);
            System.out.println("User ID from token: " + userId);
            Long storeId = jwtUtil.getStoreIdFromToken(token);
            System.out.println("Store ID from token: " + storeId);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            // 验证文件
            if (file.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "文件不能为空"));
            }

            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return ResponseEntity.badRequest().body(Map.of("error", "只支持图片文件"));
            }

            if (file.getSize() > 8 * 1024 * 1024) { // 8MB
                return ResponseEntity.badRequest().body(Map.of("error", "文件大小不能超过8MB"));
            }

            // 生成文件名
            String fileName = "store-logos/" + storeId + "/" + UUID.randomUUID().toString() + getFileExtension(file.getOriginalFilename());

            // 删除旧的头像文件
            if (store.getLogoUrl() != null && !store.getLogoUrl().isEmpty()) {
                ossService.deleteObject(store.getLogoUrl());
            }

            // 上传新文件到OSS
            String logoUrl = uploadFileToOSS(file, fileName);

            // 更新数据库
            store.setLogoUrl(logoUrl);
            storeRepository.save(store);

            // 记录活动
            logActivity(userId, storeId, "UPLOAD_LOGO", "上传了店铺头像");

            return ResponseEntity.ok(Map.of("logoUrl", logoUrl));

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "上传失败"));
        }
    }

    /**
     * 上传店铺横幅
     */
    @PostMapping("/upload-banner")
    public ResponseEntity<?> uploadBanner(@RequestHeader("Authorization") String authHeader,
                                         @RequestParam("banner") MultipartFile file) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            // 验证文件
            if (file.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "文件不能为空"));
            }

            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return ResponseEntity.badRequest().body(Map.of("error", "只支持图片文件"));
            }

            if (file.getSize() > 8 * 1024 * 1024) { // 8MB
                return ResponseEntity.badRequest().body(Map.of("error", "文件大小不能超过8MB"));
            }

            // 生成文件名
            String fileName = "store-banners/" + storeId + "/" + UUID.randomUUID().toString() + getFileExtension(file.getOriginalFilename());

            // 删除旧的横幅文件
            if (store.getBannerUrl() != null && !store.getBannerUrl().isEmpty()) {
                ossService.deleteObject(store.getBannerUrl());
            }

            // 上传新文件到OSS
            String bannerUrl = uploadFileToOSS(file, fileName);

            // 更新数据库
            store.setBannerUrl(bannerUrl);
            storeRepository.save(store);

            // 记录活动
            logActivity(userId, storeId, "UPLOAD_BANNER", "上传了店铺横幅");

            return ResponseEntity.ok(Map.of("bannerUrl", bannerUrl));

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "上传失败"));
        }
    }

    /**
     * 上传营业执照
     */
    @PostMapping("/upload-license")
    public ResponseEntity<?> uploadLicense(@RequestHeader("Authorization") String authHeader,
                                          @RequestParam("license") MultipartFile file) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            // 验证文件
            if (file.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of("error", "文件不能为空"));
            }

            String contentType = file.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return ResponseEntity.badRequest().body(Map.of("error", "只支持图片文件"));
            }

            if (file.getSize() > 8 * 1024 * 1024) { // 8MB
                return ResponseEntity.badRequest().body(Map.of("error", "文件大小不能超过8MB"));
            }

            // 生成文件名
            String fileName = "store-licenses/" + storeId + "/" + UUID.randomUUID().toString() + getFileExtension(file.getOriginalFilename());

            // 删除旧的营业执照文件
            if (store.getLicenseUrl() != null && !store.getLicenseUrl().isEmpty()) {
                ossService.deleteObject(store.getLicenseUrl());
            }

            // 上传新文件到OSS
            String licenseUrl = uploadFileToOSS(file, fileName);

            // 更新数据库
            store.setLicenseUrl(licenseUrl);
            storeRepository.save(store);

            // 记录活动
            logActivity(userId, storeId, "UPLOAD_LICENSE", "上传了营业执照");

            return ResponseEntity.ok(Map.of("licenseUrl", licenseUrl));

        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "上传失败"));
        }
    }

    /**
     * 上传文件到OSS
     */
    private String uploadFileToOSS(MultipartFile file, String fileName) throws Exception {
        OSS ossClient = new OSSClientBuilder().build(ossEndpoint, accessKeyId, accessKeySecret);

        try {
            ossClient.putObject(bucketName, fileName, file.getInputStream());
            // 使用配置的endpoint生成正确的URL
            String endpointDomain = ossEndpoint.replace("https://", "").replace("http://", "");
            return "https://" + bucketName + "." + endpointDomain + "/" + fileName;
        } finally {
            ossClient.shutdown();
        }
    }

    /**
     * 记录用户活动
     */
    private void logActivity(Long userId, Long storeId, String actionType, String actionDescription) {
        try {
            ActivityLog activityLog = new ActivityLog(userId, storeId, actionType, actionDescription);

            // 获取请求上下文信息
            jakarta.servlet.http.HttpServletRequest request =
                ((org.springframework.web.context.request.ServletRequestAttributes)
                    org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes()).getRequest();

            // 设置IP地址
            String ipAddress = getClientIpAddress(request);
            activityLog.setIpAddress(ipAddress);

            // 设置User-Agent
            String userAgent = request.getHeader("User-Agent");
            if (userAgent != null && userAgent.length() > 500) {
                userAgent = userAgent.substring(0, 500); // 限制长度
            }
            activityLog.setUserAgent(userAgent);

            // 设置相关详细信息（JSON格式）
            Map<String, Object> details = new HashMap<>();
            details.put("timestamp", System.currentTimeMillis());
            details.put("requestUri", request.getRequestURI());
            details.put("method", request.getMethod());
            activityLog.setDetails(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(details));

            activityLogRepository.save(activityLog);
        } catch (Exception e) {
            // 记录活动失败不影响主业务流程
            System.err.println("记录活动失败: " + e.getMessage());
        }
    }

    /**
     * 获取客户端真实IP地址
     */
    private String getClientIpAddress(jakarta.servlet.http.HttpServletRequest request) {
        String ipAddress = request.getHeader("X-Forwarded-For");
        if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getHeader("Proxy-Client-IP");
        }
        if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getHeader("HTTP_CLIENT_IP");
        }
        if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getHeader("HTTP_X_FORWARDED_FOR");
        }
        if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getRemoteAddr();
        }

        // 如果有多个IP，取第一个
        if (ipAddress != null && ipAddress.contains(",")) {
            ipAddress = ipAddress.split(",")[0].trim();
        }

        return ipAddress;
    }

    /**
     * 获取文件扩展名
     */
    private String getFileExtension(String filename) {
        if (filename == null || filename.lastIndexOf('.') == -1) {
            return ".jpg"; // 默认扩展名
        }
        return filename.substring(filename.lastIndexOf('.'));
    }

    /**
     * 获取店铺统计数据
     */
    @GetMapping("/dashboard/stats")
    public ResponseEntity<?> getDashboardStats(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            // 从数据库中获取真实的统计数据（按店铺过滤）
            Map<String, Object> stats = new HashMap<>();

            try {
                // 查询当前店铺的商品数量（只统计未删除的商品）
                String productCountSql = "SELECT COUNT(*) FROM products WHERE store_id = ? AND is_active = 1 AND is_deleted = 0";
                Long productCount = ((Number) entityManager.createNativeQuery(productCountSql)
                    .setParameter(1, storeId)
                    .getSingleResult()).longValue();
                stats.put("products", productCount);

                // 查询当前店铺的商品分类数量
                String categoryCountSql = "SELECT COUNT(*) FROM categories WHERE store_id = ? AND is_active = 1";
                Long categoryCount = ((Number) entityManager.createNativeQuery(categoryCountSql)
                    .setParameter(1, storeId)
                    .getSingleResult()).longValue();
                stats.put("categories", categoryCount);

                // 查询当前店铺今日销售额：通过 order_items 关联到店铺（orders.user_id 是买家ID，非商家ID）
                String todaySalesSql = """
                    SELECT COALESCE(SUM(oi.total_price), 0)
                    FROM order_items oi
                    JOIN orders o ON oi.order_id = o.id
                    WHERE oi.store_id = ?
                        AND DATE(o.created_at) = CURDATE()
                        AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                    """;
                Double todaySales = ((Number) entityManager.createNativeQuery(todaySalesSql)
                    .setParameter(1, storeId)
                    .getSingleResult()).doubleValue();
                stats.put("todaySales", todaySales);

                // 查询总销售额：通过 order_items 关联到店铺
                String totalSalesSql = """
                    SELECT COALESCE(SUM(oi.total_price), 0)
                    FROM order_items oi
                    JOIN orders o ON oi.order_id = o.id
                    WHERE oi.store_id = ?
                        AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                    """;
                Double totalSales = ((Number) entityManager.createNativeQuery(totalSalesSql)
                    .setParameter(1, storeId)
                    .getSingleResult()).doubleValue();
                stats.put("totalSales", totalSales);

                // 查询订单数量：通过 order_items 关联到店铺，使用 DISTINCT 避免同一订单多个商品重复计数
                String orderCountSql = """
                    SELECT COUNT(DISTINCT o.id)
                    FROM orders o
                    JOIN order_items oi ON oi.order_id = o.id
                    WHERE oi.store_id = ?
                        AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                    """;
                Long orderCount = ((Number) entityManager.createNativeQuery(orderCountSql)
                    .setParameter(1, storeId)
                    .getSingleResult()).longValue();
                stats.put("orders", orderCount);

                // 查询今日订单数量：通过 order_items 关联到店铺
                String todayOrderCountSql = """
                    SELECT COUNT(DISTINCT o.id)
                    FROM orders o
                    JOIN order_items oi ON oi.order_id = o.id
                    WHERE oi.store_id = ?
                        AND DATE(o.created_at) = CURDATE()
                        AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                    """;
                Long todayOrderCount = ((Number) entityManager.createNativeQuery(todayOrderCountSql)
                    .setParameter(1, storeId)
                    .getSingleResult()).longValue();
                stats.put("todayOrders", todayOrderCount);

            } catch (Exception e) {
                System.out.println("查询统计数据失败，使用默认数据: " + e.getMessage());
                // 查询失败时返回默认数据
                stats.put("products", 0L);
                stats.put("categories", 0L);
                stats.put("todaySales", 0.0);
                stats.put("totalSales", 0.0);
                stats.put("orders", 0L);
                stats.put("todayOrders", 0L);
            }

            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "获取统计数据失败"));
        }
    }

    /**
     * 获取销售趋势数据（用于图表展示）
     * @param days 返回最近多少天的数据，默认7天
     */
    @GetMapping("/dashboard/sales-trend")
    public ResponseEntity<?> getSalesTrend(
            @RequestHeader("Authorization") String authHeader,
            @RequestParam(defaultValue = "7") int days) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            // 限制天数范围
            if (days < 7) days = 7;
            if (days > 30) days = 30;

            List<Map<String, Object>> trendData = new ArrayList<>();

            try {
                // 查询最近days天的销售数据：通过 order_items 关联到店铺（orders.user_id 是买家ID，非商家ID）
                String sql = """
                    SELECT
                        DATE(o.created_at) as date,
                        COALESCE(SUM(oi.total_price), 0) as sales,
                        COUNT(DISTINCT o.id) as orderCount
                    FROM orders o
                    JOIN order_items oi ON oi.order_id = o.id
                    WHERE oi.store_id = ?
                        AND o.created_at >= DATE_SUB(CURDATE(), INTERVAL ? DAY)
                        AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                    GROUP BY DATE(o.created_at)
                    ORDER BY date ASC
                    """;

                @SuppressWarnings("unchecked")
                List<Object[]> results = entityManager.createNativeQuery(sql)
                    .setParameter(1, storeId)
                    .setParameter(2, days)
                    .getResultList();

                // 将查询结果转换为日期-数据的Map
                Map<String, Map<String, Object>> dataMap = new LinkedHashMap<>();
                for (Object[] row : results) {
                    String date = row[0].toString();
                    Map<String, Object> dayData = new HashMap<>();
                    dayData.put("sales", ((Number) row[1]).doubleValue());
                    dayData.put("orderCount", ((Number) row[2]).longValue());
                    dataMap.put(date, dayData);
                }

                // 补齐所有日期（没有订单的日期也要显示）
                LocalDate today = LocalDate.now();
                for (int i = days - 1; i >= 0; i--) {
                    LocalDate date = today.minusDays(i);
                    String dateStr = date.toString();
                    Map<String, Object> dayData = dataMap.getOrDefault(dateStr, Map.of("sales", 0.0, "orderCount", 0L));
                    Map<String, Object> data = new HashMap<>();
                    data.put("date", dateStr);
                    data.put("sales", dayData.get("sales"));
                    data.put("orderCount", dayData.get("orderCount"));
                    trendData.add(data);
                }

            } catch (Exception e) {
                System.out.println("查询销售趋势失败: " + e.getMessage());
                // 返回空数据
                LocalDate today = LocalDate.now();
                for (int i = days - 1; i >= 0; i--) {
                    LocalDate date = today.minusDays(i);
                    Map<String, Object> data = new HashMap<>();
                    data.put("date", date.toString());
                    data.put("sales", 0.0);
                    data.put("orderCount", 0L);
                    trendData.add(data);
                }
            }

            return ResponseEntity.ok(trendData);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "获取销售趋势失败"));
        }
    }

    /**
     * 获取退款趋势统计（用于折线图）
     */
    @GetMapping("/dashboard/refund-trend")
    public ResponseEntity<?> getRefundTrend(
            @RequestHeader("Authorization") String authHeader,
            @RequestParam(defaultValue = "30") int days) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            List<Map<String, Object>> trendData = new ArrayList<>();

            try {
                // 查询最近days天的退款趋势
                String sql = """
                    SELECT
                        DATE(rr.created_at) as refundDate,
                        COUNT(DISTINCT rr.id) as refundCount,
                        COALESCE(SUM(rr.amount), 0) as refundAmount,
                        SUM(CASE WHEN rr.status = 'PENDING' THEN 1 ELSE 0 END) as pendingCount,
                        SUM(CASE WHEN rr.status = 'APPROVED' THEN 1 ELSE 0 END) as approvedCount,
                        SUM(CASE WHEN rr.status = 'REJECTED' THEN 1 ELSE 0 END) as rejectedCount
                    FROM refund_requests rr
                    JOIN refund_items ri ON rr.id = ri.refund_request_id
                    WHERE ri.store_id = ?
                        AND rr.created_at >= DATE_SUB(CURDATE(), INTERVAL ? DAY)
                    GROUP BY DATE(rr.created_at)
                    ORDER BY refundDate ASC
                    """;

                @SuppressWarnings("unchecked")
                List<Object[]> results = entityManager.createNativeQuery(sql)
                    .setParameter(1, storeId)
                    .setParameter(2, days)
                    .getResultList();

                for (Object[] row : results) {
                    Map<String, Object> data = new HashMap<>();
                    data.put("date", row[0]);
                    data.put("refundCount", ((Number) row[1]).longValue());
                    data.put("refundAmount", ((Number) row[2]).doubleValue());
                    data.put("pendingCount", ((Number) row[3]).longValue());
                    data.put("approvedCount", ((Number) row[4]).longValue());
                    data.put("rejectedCount", ((Number) row[5]).longValue());
                    trendData.add(data);
                }

            } catch (Exception e) {
                System.out.println("查询退款趋势失败: " + e.getMessage());
            }

            return ResponseEntity.ok(trendData);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "获取退款趋势失败"));
        }
    }

    /**
     * 获取订单状态分布数据（用于饼图）
     */
    @GetMapping("/dashboard/order-status")
    public ResponseEntity<?> getOrderStatus(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            List<Map<String, Object>> statusData = new ArrayList<>();

            // 订单状态中文映射（与 App Order.kt 保持一致）
            Map<String, String> statusMap = new LinkedHashMap<>();
            statusMap.put("PENDING", "待支付");
            statusMap.put("PENDING_SHIPPED", "待发货");
            statusMap.put("SHIPPED", "已发货");
            statusMap.put("DELIVERED", "已送达");
            statusMap.put("COMPLETED", "已完成");
            statusMap.put("CANCELLED", "已取消");
            statusMap.put("REFUNDED", "已退款");
            statusMap.put("REFUND_PENDING", "退款中");
            statusMap.put("REFUND_REJECTED", "拒绝退款");
            statusMap.put("PARTIAL_REFUND_COMPLETED", "部分退款完成");
            statusMap.put("EXPIRED", "已过期");

            try {
                // 通过 order_items 关联到店铺，统计每个订单状态下的订单数和销售额（订单数去重）
                String sql = """
                    SELECT
                        o.status,
                        COUNT(DISTINCT o.id) as orderCount,
                        COALESCE(SUM(oi.total_price), 0) as sales
                    FROM orders o
                    JOIN order_items oi ON oi.order_id = o.id
                    WHERE oi.store_id = ?
                    GROUP BY o.status
                    """;

                @SuppressWarnings("unchecked")
                List<Object[]> results = entityManager.createNativeQuery(sql)
                    .setParameter(1, storeId)
                    .getResultList();

                for (Object[] row : results) {
                    String status = (String) row[0];
                    Map<String, Object> data = new HashMap<>();
                    data.put("status", status);  // 原始英文状态码，用于前端颜色查找
                    data.put("name", statusMap.getOrDefault(status, status));  // 中文显示名称
                    data.put("value", ((Number) row[1]).longValue());
                    data.put("sales", ((Number) row[2]).doubleValue());
                    statusData.add(data);
                }

            } catch (Exception e) {
                System.out.println("查询订单状态失败: " + e.getMessage());
            }

            return ResponseEntity.ok(statusData);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "获取订单状态失败"));
        }
    }

    /**
     * 获取销售分类占比数据（用于饼图）
     * 按店铺的商品分类统计销售额占比
     */
    @GetMapping("/dashboard/category-ratio")
    public ResponseEntity<?> getCategoryRatio(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            List<Map<String, Object>> categoryData = new ArrayList<>();

            try {
                // 按商品一级分类统计销售额
                String sql = """
                    SELECT
                        COALESCE(c.name, '未分类') as categoryName,
                        COALESCE(SUM(oi.total_price), 0) as sales,
                        COUNT(DISTINCT o.id) as orderCount
                    FROM orders o
                    JOIN order_items oi ON oi.order_id = o.id
                    JOIN products p ON oi.product_id = p.id
                    LEFT JOIN categories c ON p.category_id = c.id
                    WHERE oi.store_id = ?
                        AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                    GROUP BY c.id, c.name
                    ORDER BY sales DESC
                    """;

                @SuppressWarnings("unchecked")
                List<Object[]> results = entityManager.createNativeQuery(sql)
                    .setParameter(1, storeId)
                    .getResultList();

                for (Object[] row : results) {
                    Map<String, Object> data = new HashMap<>();
                    data.put("name", row[0]);
                    data.put("sales", ((Number) row[1]).doubleValue());
                    data.put("orderCount", ((Number) row[2]).longValue());
                    categoryData.add(data);
                }

            } catch (Exception e) {
                System.out.println("查询分类占比失败: " + e.getMessage());
            }

            return ResponseEntity.ok(categoryData);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "获取分类占比失败"));
        }
    }

    /**
     * 获取热门商品销售排行（用于饼图/柱状图）
     * 统计店铺下销售额最高的商品排行
     */
    @GetMapping("/dashboard/top-products")
    public ResponseEntity<?> getTopProducts(
            @RequestHeader("Authorization") String authHeader,
            @RequestParam(defaultValue = "10") int limit) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            if (limit < 1) limit = 1;
            if (limit > 50) limit = 50;

            List<Map<String, Object>> productData = new ArrayList<>();

            try {
                // 按商品统计销售额排行
                String sql = """
                    SELECT
                        p.id as productId,
                        p.title as productTitle,
                        p.image_url as productImage,
                        COALESCE(SUM(oi.total_price), 0) as sales,
                        COUNT(DISTINCT o.id) as orderCount,
                        SUM(oi.quantity) as totalQuantity
                    FROM orders o
                    JOIN order_items oi ON oi.order_id = o.id
                    JOIN products p ON oi.product_id = p.id
                    WHERE oi.store_id = ?
                        AND o.status IN ('PENDING_SHIPPED', 'SHIPPED', 'DELIVERED', 'COMPLETED')
                    GROUP BY p.id, p.title, p.image_url
                    ORDER BY sales DESC
                    LIMIT ?
                    """;

                @SuppressWarnings("unchecked")
                List<Object[]> results = entityManager.createNativeQuery(sql)
                    .setParameter(1, storeId)
                    .setParameter(2, limit)
                    .getResultList();

                int rank = 1;
                for (Object[] row : results) {
                    Map<String, Object> data = new HashMap<>();
                    data.put("rank", rank++);
                    data.put("productId", ((Number) row[0]).longValue());
                    data.put("productTitle", row[1] != null ? row[1] : "商品");
                    data.put("productImage", row[2] != null ? row[2] : "");
                    data.put("sales", ((Number) row[3]).doubleValue());
                    data.put("orderCount", ((Number) row[4]).longValue());
                    data.put("totalQuantity", ((Number) row[5]).longValue());
                    productData.add(data);
                }

            } catch (Exception e) {
                System.out.println("查询热门商品失败: " + e.getMessage());
            }

            return ResponseEntity.ok(productData);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "获取热门商品失败"));
        }
    }

    /**
     * 获取最近活动（支持分页）
     */
    @GetMapping("/dashboard/activities")
    public ResponseEntity<?> getRecentActivities(
            @RequestHeader("Authorization") String authHeader,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        try {
            String token = authHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Long storeId = jwtUtil.getStoreIdFromToken(token);

            Stores store = storeRepository.findById(storeId).orElse(null);
            if (store == null || !store.getUserId().equals(userId)) {
                return ResponseEntity.status(403).body(Map.of("error", "无权限访问该店铺"));
            }

            List<Map<String, Object>> allActivities = new ArrayList<>();

            // 添加商家审批通过活动
            String approvalTime = store.getCreatedAt() != null
                ? store.getCreatedAt().toString().replace("T", " ")
                : "2024-01-18 16:45:00";

            Map<String, Object> approvalActivity = new HashMap<>();
            approvalActivity.put("id", 0); // 使用0作为固定ID
            approvalActivity.put("description", "商家审批通过");
            approvalActivity.put("time", approvalTime);
            approvalActivity.put("actionType", "APPROVE_MERCHANT");
            allActivities.add(approvalActivity);

            // 查询真实的活动日志
            try {
                org.springframework.data.domain.Pageable pageable =
                    org.springframework.data.domain.PageRequest.of(0, 100); // 获取前100条记录
                org.springframework.data.domain.Page<ActivityLog> activityLogPage =
                    activityLogRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);

                for (ActivityLog log : activityLogPage.getContent()) {
                    Map<String, Object> activity = new HashMap<>();
                    activity.put("id", log.getId());
                    activity.put("description", log.getActionDescription());
                    activity.put("time", log.getCreatedAt().toString().replace("T", " "));
                    activity.put("actionType", log.getActionType());
                    activity.put("ipAddress", log.getIpAddress());
                    activity.put("userAgent", log.getUserAgent());
                    activity.put("details", log.getDetails());
                    allActivities.add(activity);
                }
            } catch (Exception e) {
                System.err.println("查询活动日志失败: " + e.getMessage());
                // 继续执行，不影响基本功能
            }

            // 按时间倒序排序
            allActivities.sort((a, b) -> {
                String timeA = (String) a.get("time");
                String timeB = (String) b.get("time");
                return timeB.compareTo(timeA); // 降序排列
            });

            // 实现分页 (page从0开始)
            int startIndex = page * size;
            int endIndex = Math.min(startIndex + size, allActivities.size());
            List<Map<String, Object>> pageActivities = startIndex < allActivities.size()
                ? allActivities.subList(startIndex, endIndex)
                : new ArrayList<>();

            Map<String, Object> result = new HashMap<>();
            result.put("activities", pageActivities);
            result.put("total", allActivities.size());
            result.put("page", page);
            result.put("size", size);
            result.put("totalPages", (int) Math.ceil((double) allActivities.size() / size));

            return ResponseEntity.ok(result);
        } catch (Exception e) {
            System.err.println("获取活动数据失败: " + e.getMessage());
            return ResponseEntity.status(500).body(Map.of("error", "获取活动数据失败"));
        }
    }
}