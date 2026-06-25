package com.tiktok.merchant.controller;

import com.tiktok.merchant.config.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.time.LocalDateTime;

// 注释使用中文，便于项目维护
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    // 存储二维码登录会话：sessionId -> {userId, storeId, createdTime, confirmed}
    private static final ConcurrentHashMap<String, Map<String, Object>> qrLoginSessions = new ConcurrentHashMap<>();
    private static final int SESSION_TIMEOUT_MINUTES = 5; // 会话超时时间5分钟

    /**
     * 检查当前商家账号状态（用于商家后台实时检测封禁状态）
     */
    @GetMapping("/check-store-status")
    public ResponseEntity<?> checkStoreStatus(@RequestHeader("Authorization") String tokenHeader) {
        if (tokenHeader == null || !tokenHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        }
        try {
            String token = tokenHeader.substring(7);
            Long userId = jwtUtil.getUserIdFromToken(token);
            Map<String, Object> store = jdbcTemplate.queryForMap(
                "SELECT id, user_id, name, status FROM stores WHERE user_id = ?", userId);
            String status = (String) store.get("status");
            return ResponseEntity.ok(Map.of(
                "status", status,
                "store", Map.of(
                    "id", store.get("id"),
                    "name", store.get("name"),
                    "status", status
                )
            ));
        } catch (Exception e) {
            return ResponseEntity.status(403).body(Map.of("error", "店铺不存在"));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        if (username == null || password == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "参数缺失"));
        }
        Map<String, Object> user;
        try {
            user = jdbcTemplate.queryForMap("SELECT id, username, password FROM users WHERE username = ?", username);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "用户名或密码错误"));
        }
        String hashed = (String) user.get("password");
        if (!passwordEncoder.matches(password, hashed)) {
            return ResponseEntity.status(401).body(Map.of("error", "用户名或密码错误"));
        }
        Long userId = ((Number) user.get("id")).longValue();
        // 检查 stores 表，确认用户拥有店铺
        Map<String, Object> store;
        try {
            store = jdbcTemplate.queryForMap("SELECT id, user_id, name, status FROM stores WHERE user_id = ?", userId);
        } catch (Exception e) {
            return ResponseEntity.status(403).body(Map.of("error", "店铺未创建或未通过审批"));
        }
        // 检查店铺状态
        String storeStatus = (String) store.get("status");
        if (!"ACTIVE".equals(storeStatus)) {
            if ("SUSPENDED".equals(storeStatus)) {
                return ResponseEntity.status(403).body(Map.of("error", "您的商家账号已被暂停，如有疑问请联系客服"));
            } else if ("CLOSED".equals(storeStatus)) {
                return ResponseEntity.status(403).body(Map.of("error", "您的商家账号已被关闭"));
            } else {
                return ResponseEntity.status(403).body(Map.of("error", "商家账号状态异常"));
            }
        }
        Long storeId = ((Number) store.get("id")).longValue();
        String token = jwtUtil.generateToken(userId, storeId);
        return ResponseEntity.ok(Map.of(
                "token", token,
                "store", Map.of(
                        "id", store.get("id"),
                        "name", store.get("name"),
                        "status", store.get("status")
                )
        ));
    }

    /**
     * 生成二维码登录会话
     */
    @PostMapping("/generate-qr")
    public ResponseEntity<?> generateQrCode() {
        String sessionId = UUID.randomUUID().toString();
        Map<String, Object> sessionData = new java.util.HashMap<>();
        sessionData.put("createdTime", LocalDateTime.now());
        sessionData.put("confirmed", false);

        qrLoginSessions.put(sessionId, sessionData);

        // 二维码内容格式：merchant_login:{sessionId}
        String qrContent = "merchant_login:" + sessionId;

        return ResponseEntity.ok(Map.of(
                "sessionId", sessionId,
                "qrContent", qrContent,
                "expiresIn", SESSION_TIMEOUT_MINUTES * 60 // 过期时间（秒）
        ));
    }

    /**
     * 扫码二维码（由移动端调用，使用当前用户的token）
     */
    @PostMapping("/scan-qr")
    public ResponseEntity<?> scanQr(@RequestBody Map<String, String> body) {
        String sessionId = body.get("sessionId");
        String token = body.get("token");

        // 调试日志
        System.out.println("scanQr called with sessionId: " + sessionId + ", token: " + (token != null ? "present" : "null"));

        if (sessionId == null || token == null) {
            System.out.println("Missing parameters");
            return ResponseEntity.badRequest().body(Map.of("error", "参数缺失"));
        }

        // 检查会话是否存在且未过期
        Map<String, Object> sessionData = qrLoginSessions.get(sessionId);
        if (sessionData == null) {
            System.out.println("Session not found for sessionId: " + sessionId);
            return ResponseEntity.badRequest().body(Map.of("error", "无效的登录会话"));
        }

        LocalDateTime createdTime = (LocalDateTime) sessionData.get("createdTime");
        if (createdTime.plusMinutes(SESSION_TIMEOUT_MINUTES).isBefore(LocalDateTime.now())) {
            qrLoginSessions.remove(sessionId);
            System.out.println("Session expired for sessionId: " + sessionId);
            return ResponseEntity.badRequest().body(Map.of("error", "登录会话已过期"));
        }

        if ((Boolean) sessionData.get("confirmed")) {
            System.out.println("Session already confirmed for sessionId: " + sessionId);
            return ResponseEntity.badRequest().body(Map.of("error", "登录会话已被使用"));
        }

        // 从token中解析用户ID
        Long userId;
        try {
            Map<String, Object> claims = jwtUtil.getClaimsFromToken(token);
            System.out.println("Token claims: " + claims);
            if (claims == null) {
                System.out.println("Token claims is null");
                return ResponseEntity.status(401).body(Map.of("error", "无效的登录凭证"));
            }
            Object userIdObj = claims.get("userId");
            System.out.println("userId object: " + userIdObj + ", type: " + (userIdObj != null ? userIdObj.getClass() : "null"));
            userId = jwtUtil.getUserIdFromToken(token);
            System.out.println("Token parsed successfully, userId: " + userId);
        } catch (Exception e) {
            System.out.println("Failed to parse token: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(401).body(Map.of("error", "无效的登录凭证"));
        }

        // 检查用户是否存在
        Map<String, Object> user;
        try {
            user = jdbcTemplate.queryForMap("SELECT id, username FROM users WHERE id = ?", userId);
            System.out.println("User found: " + user.get("username"));
        } catch (Exception e) {
            System.out.println("User not found for userId: " + userId);
            return ResponseEntity.status(401).body(Map.of("error", "用户不存在"));
        }

        // 检查 stores 表，确认用户拥有店铺
        Map<String, Object> store;
        try {
            store = jdbcTemplate.queryForMap("SELECT id, user_id, name, status FROM stores WHERE user_id = ?", userId);
            System.out.println("Store found with status: " + store.get("status"));
        } catch (Exception e) {
            System.out.println("Store not found for userId: " + userId);
            return ResponseEntity.status(403).body(Map.of("error", "您还没有注册商家，请先注册商家账号"));
        }

        String storeStatus = (String) store.get("status");
        if (!"ACTIVE".equals(storeStatus)) {
            System.out.println("Store status not active: " + storeStatus);
            if ("SUSPENDED".equals(storeStatus)) {
                return ResponseEntity.status(403).body(Map.of("error", "您的商家账号已被暂停，如有疑问请联系客服"));
            } else if ("CLOSED".equals(storeStatus)) {
                return ResponseEntity.status(403).body(Map.of("error", "您的商家账号已被关闭"));
            } else {
                return ResponseEntity.status(403).body(Map.of("error", "商家账号状态异常"));
            }
        }

        // 设置为已扫码状态
        sessionData.put("scanned", true);
        sessionData.put("scannedTime", LocalDateTime.now());
        sessionData.put("userId", userId);
        sessionData.put("storeId", store.get("id"));
        sessionData.put("store", store);

        System.out.println("QR code scanned successfully for sessionId: " + sessionId);
        return ResponseEntity.ok(Map.of("message", "扫码成功，等待确认"));
    }

    /**
     * 确认二维码登录（由移动端调用，用户点击确认后）
     */
    @PostMapping("/confirm-qr-login")
    public ResponseEntity<?> confirmQrLogin(@RequestBody Map<String, String> body) {
        String sessionId = body.get("sessionId");

        // 调试日志
        System.out.println("confirmQrLogin called with sessionId: " + sessionId);

        if (sessionId == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "参数缺失"));
        }

        // 检查会话是否存在且未过期
        Map<String, Object> sessionData = qrLoginSessions.get(sessionId);
        if (sessionData == null) {
            System.out.println("Session not found for sessionId: " + sessionId);
            return ResponseEntity.badRequest().body(Map.of("error", "无效的登录会话"));
        }

        LocalDateTime createdTime = (LocalDateTime) sessionData.get("createdTime");
        if (createdTime.plusMinutes(SESSION_TIMEOUT_MINUTES).isBefore(LocalDateTime.now())) {
            qrLoginSessions.remove(sessionId);
            System.out.println("Session expired for sessionId: " + sessionId);
            return ResponseEntity.badRequest().body(Map.of("error", "登录会话已过期"));
        }

        if ((Boolean) sessionData.get("confirmed")) {
            System.out.println("Session already confirmed for sessionId: " + sessionId);
            return ResponseEntity.badRequest().body(Map.of("error", "登录会话已被使用"));
        }

        // 设置为已确认状态
        sessionData.put("confirmed", true);

        return ResponseEntity.ok(Map.of("message", "登录确认成功"));
    }

    /**
     * 检查二维码登录状态（由前端轮询调用）
     */
    @GetMapping("/qr-login-status/{sessionId}")
    public ResponseEntity<?> checkQrLoginStatus(@PathVariable String sessionId) {
        Map<String, Object> sessionData = qrLoginSessions.get(sessionId);
        if (sessionData == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "无效的登录会话"));
        }

        LocalDateTime createdTime = (LocalDateTime) sessionData.get("createdTime");
        if (createdTime.plusMinutes(SESSION_TIMEOUT_MINUTES).isBefore(LocalDateTime.now())) {
            qrLoginSessions.remove(sessionId);
            return ResponseEntity.ok(Map.of("status", "expired"));
        }

        Boolean confirmed = (Boolean) sessionData.get("confirmed");
        Boolean scanned = (Boolean) sessionData.getOrDefault("scanned", false);

        // 如果处于scanned状态超过30秒，自动恢复到waiting状态
        if (scanned && sessionData.containsKey("scannedTime")) {
            LocalDateTime scannedTime = (LocalDateTime) sessionData.get("scannedTime");
            if (scannedTime.plusSeconds(30).isBefore(LocalDateTime.now())) {
                sessionData.remove("scanned");
                sessionData.remove("scannedTime");
                scanned = false;
            }
        }

        if (confirmed) {
            // 登录已确认，生成token并清理会话
            Long userId = ((Number) sessionData.get("userId")).longValue();
            Long storeId = ((Number) sessionData.get("storeId")).longValue();
            Map<String, Object> store = (Map<String, Object>) sessionData.get("store");

            String token = jwtUtil.generateToken(userId, storeId);

            // 清理会话
            qrLoginSessions.remove(sessionId);

            return ResponseEntity.ok(Map.of(
                    "status", "confirmed",
                    "token", token,
                    "store", Map.of(
                            "id", store.get("id"),
                            "name", store.get("name"),
                            "status", store.get("status")
                    )
            ));
        } else if (scanned) {
            return ResponseEntity.ok(Map.of("status", "scanned"));
        } else {
            return ResponseEntity.ok(Map.of("status", "waiting"));
        }
    }

    /**
     * 取消扫码（由移动端调用，用户取消扫码时）
     */
    @PostMapping("/cancel-qr-scan")
    public ResponseEntity<?> cancelQrScan(@RequestBody Map<String, String> body) {
        String sessionId = body.get("sessionId");

        // 调试日志
        System.out.println("cancelQrScan called with sessionId: " + sessionId);

        if (sessionId == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "参数缺失"));
        }

        // 检查会话是否存在
        Map<String, Object> sessionData = qrLoginSessions.get(sessionId);
        if (sessionData == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "无效的登录会话"));
        }

        // 清除scanned状态，让前端回到waiting状态
        sessionData.remove("scanned");

        System.out.println("QR scan cancelled for sessionId: " + sessionId);
        return ResponseEntity.ok(Map.of("message", "扫码已取消"));
    }
}

