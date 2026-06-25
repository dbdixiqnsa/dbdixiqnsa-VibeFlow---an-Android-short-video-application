package com.tiktok.merchant.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import jakarta.servlet.http.HttpServletRequest;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 聊天相关 REST 接口（供商家前端调用）
 * 注：为了实现快速集成，此 Controller 直接使用 JdbcTemplate 从共享数据库读取 chat_sessions 与 messages 数据。
 * 后续可改为通过 chat-service 的 REST/Feign 调用。
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    private static final Logger logger = LoggerFactory.getLogger(ChatController.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private com.tiktok.merchant.config.JwtUtil jwtUtil;

    /**
     * 获取店铺相关的会话列表（按最后消息时间降序）
     * @param page 分页页码（0-based）
     * @param size 每页大小
     */
    @GetMapping("/sessions")
    public ResponseEntity<List<Map<String, Object>>> getSessions(@RequestHeader("Authorization") String authHeader,
                                                                 @RequestParam(value = "page", defaultValue = "0") int page,
                                                                 @RequestParam(value = "size", defaultValue = "20") int size) {
        // 从Authorization header获取token
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).body(List.of());
        }
        
        String token = authHeader.substring(7);
        
        // 从token获取storeId
        Long storeId = null;
        Long ownerUserId = null;
        try {
            storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(List.of());
            }
            
            // 通过 stores 表获取店铺 owner 对应的 user_id（商家用户）
            ownerUserId = jdbcTemplate.queryForObject("SELECT user_id FROM stores WHERE id = ?", new Object[]{storeId}, Long.class);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(List.of());
        }

        int offset = page * size;
        // 使用专门的商家会话表 merchant_chat_sessions
        // 兼容历史数据：商家 ID 可能存为 stores.id 或 user_id，故同时匹配 ownerUserId 与 storeId
        // 使用 LEFT JOIN 一次性获取用户 displayName 与 avatar，避免 N+1 查询
        // 注意：users 表列为 nickname, username, avatar（无 display_name/name 列），使用兼容列名避免 SQL 错误
        String sql = "SELECT m.id, m.user_id AS userId, m.merchant_user_id AS merchantUserId, m.last_message_id AS lastMessageId, m.last_message_content AS lastMessageContent, m.last_message_time AS lastMessageTime, m.unread_count_user AS unreadCountUser, m.unread_count_merchant AS unreadCountMerchant, m.is_active AS isActive, COALESCE(u.nickname, u.username, '') AS displayName, u.avatar AS avatarUrl " +
                "FROM merchant_chat_sessions m LEFT JOIN users u ON m.user_id = u.id " +
                "WHERE m.merchant_user_id = ? OR m.merchant_user_id = ? ORDER BY m.last_message_time DESC LIMIT ? OFFSET ?";
        List<Map<String, Object>> sessions = jdbcTemplate.queryForList(sql, ownerUserId, storeId, size, offset);

        // 调试日志：打印返回会话数量与前几条用于快速排查
        try {
            logger.debug("getSessions for storeId={}, ownerUserId={} returned {} sessions", storeId, ownerUserId, sessions == null ? 0 : sessions.size());
            if (sessions != null && !sessions.isEmpty()) {
                int preview = Math.min(3, sessions.size());
                for (int i = 0; i < preview; i++) {
                    Map<String, Object> s = sessions.get(i);
                    logger.debug("session[{}]: id={}, userId={}, displayName={}, avatarUrl={}", i, s.get("id"), s.get("userId"), s.get("displayName"), s.get("avatarUrl"));
                }
            }
        } catch (Exception ignored) {}

        return ResponseEntity.ok(sessions);
    }

    /**
     * 返回当前店铺 / 商家用户的未读消息总数（商家视角的 unread_count_merchant 总和）
     */
    @GetMapping("/unread/total")
    public ResponseEntity<Map<String, Object>> getUnreadTotal(@RequestHeader("Authorization") String authHeader) {
        // 从Authorization header获取token
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).body(Map.of("error", "未授权"));
        }
        
        String token = authHeader.substring(7);
        
        // 从token获取storeId
        Long storeId = null;
        Long ownerUserId = null;
        try {
            storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(Map.of("error", "无权访问"));
            }
            
            // 通过 stores 表获取店铺 owner 对应的 user_id（商家用户）
            ownerUserId = jdbcTemplate.queryForObject("SELECT user_id FROM stores WHERE id = ?", new Object[]{storeId}, Long.class);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "Token无效"));
        }

        String sql = "SELECT COALESCE(SUM(unread_count_merchant), 0) AS total FROM merchant_chat_sessions WHERE merchant_user_id = ? OR merchant_user_id = ?";
        Number num = null;
        try {
            num = jdbcTemplate.queryForObject(sql, new Object[]{ownerUserId != null ? ownerUserId : storeId, storeId}, Number.class);
        } catch (Exception e) {
            // 出错时返回 0，避免影响前端显示
            Map<String, Object> resErr = new HashMap<>();
            resErr.put("unreadTotal", 0);
            return ResponseEntity.ok(resErr);
        }
        int total = num == null ? 0 : num.intValue();
        Map<String, Object> res = new HashMap<>();
        res.put("unreadTotal", total);
        return ResponseEntity.ok(res);
    }

    /**
     * 获取会话的历史消息（按时间倒序）
     * @param sessionId 会话ID
     * @param limit 限制数量
     * @param offset 偏移
     */
    @GetMapping("/sessions/{sessionId}/messages")
    public ResponseEntity<List<Map<String, Object>>> getSessionMessages(@RequestHeader("Authorization") String authHeader,
                                                                        @PathVariable("sessionId") Long sessionId,
                                                                        @RequestParam(value = "limit", defaultValue = "50") int limit,
                                                                        @RequestParam(value = "offset", defaultValue = "0") int offset) {
        // 从Authorization header获取token
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(401).body(List.of());
        }
        
        String token = authHeader.substring(7);
        
        // 从token获取storeId
        Long storeId = null;
        Long ownerUserId = null;
        try {
            storeId = jwtUtil.getStoreIdFromToken(token);
            if (storeId == null) {
                return ResponseEntity.status(403).body(List.of());
            }
            
            // 通过 stores 表获取店铺 owner 对应的 user_id（商家用户）
            ownerUserId = jdbcTemplate.queryForObject("SELECT user_id FROM stores WHERE id = ?", new Object[]{storeId}, Long.class);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(List.of());
        }
        
        // 验证会话是否属于当前商家
        Map<String, Object> session = jdbcTemplate.queryForMap("SELECT user_id AS userId, merchant_user_id AS merchantUserId FROM merchant_chat_sessions WHERE id = ?", sessionId);
        Number merchantNum = (Number) session.get("merchantUserId");
        Long merchantUserIdFromDb = merchantNum.longValue();
        
        // 验证 merchant_user_id 是否是当前商家的 ownerUserId 或 storeId
        if (!merchantUserIdFromDb.equals(ownerUserId) && !merchantUserIdFromDb.equals(storeId)) {
            return ResponseEntity.status(403).body(List.of());
        }
        
        Number userNum = (Number) session.get("userId");
        Long userId = userNum.longValue();

        // 使用 LEFT JOIN 获取发送者的 displayName 和 avatar（兼容 sender_is_merchant 标记）
        String sql = "SELECT m.id, m.user_id AS userId, m.merchant_user_id AS merchantUserId, m.sender_is_merchant AS senderIsMerchant, " +
                "CASE WHEN m.sender_is_merchant = 1 THEN m.merchant_user_id ELSE m.user_id END AS senderId, " +
                "m.content, m.message_type AS messageType, m.client_message_id AS clientMessageId, m.image_url AS imageUrl, m.is_read AS isRead, m.read_at AS readAt, m.created_at AS createdAt, m.updated_at AS updatedAt, " +
                "CASE WHEN m.sender_is_merchant = 1 THEN COALESCE(um.nickname, um.username, '') ELSE COALESCE(us.nickname, us.username, '') END AS displayName, " +
                "CASE WHEN m.sender_is_merchant = 1 THEN um.avatar ELSE us.avatar END AS avatarUrl " +
                "FROM merchant_messages m " +
                "LEFT JOIN users us ON m.user_id = us.id " +
                "LEFT JOIN users um ON m.merchant_user_id = um.id " +
                "WHERE (m.user_id = ? AND m.merchant_user_id = ?) OR (m.user_id = ? AND m.merchant_user_id = ?) " +
                "ORDER BY m.created_at DESC LIMIT ? OFFSET ?";
        List<Map<String, Object>> messages = jdbcTemplate.queryForList(sql, userId, merchantUserIdFromDb, userId, merchantUserIdFromDb, limit, offset);

        // Normalize types: ensure senderIsMerchant is boolean and senderId is present (number)
        for (Map<String, Object> m : messages) {
            Object sis = m.get("senderIsMerchant");
            boolean sisBool = false;
            if (sis instanceof Number) sisBool = ((Number) sis).intValue() == 1;
            else if (sis instanceof Boolean) sisBool = (Boolean) sis;
            else if (sis instanceof String) sisBool = "1".equals(sis) || "true".equalsIgnoreCase((String) sis);
            m.put("senderIsMerchant", sisBool);

            Object sid = m.get("senderId");
            if (sid == null) {
                // fallback using available ids
                long sId = sisBool ? ((Number) m.getOrDefault("merchantUserId", 0)).longValue() : ((Number) m.getOrDefault("userId", 0)).longValue();
                m.put("senderId", sId);
            } else {
                // ensure numeric
                if (sid instanceof Number) m.put("senderId", ((Number) sid).longValue());
                else {
                    try { m.put("senderId", Long.parseLong(String.valueOf(sid))); } catch (Exception ignored) { m.put("senderId", 0L); }
                }
            }
                // Normalize avatar fields: prefer store.logo_url for merchant senders,
                // fallback to avatarUrl/avatar when logo is unavailable.
                try {
                    String senderAvatar = null;
                    if (sisBool) {
                        try {
                            String logoSql = "SELECT logo_url FROM stores WHERE user_id = ? OR id = ? LIMIT 1";
                            // use session's merchantUserIdFromDb (from method scope)
                            senderAvatar = jdbcTemplate.queryForObject(logoSql, new Object[]{merchantUserIdFromDb, merchantUserIdFromDb}, String.class);
                        } catch (Exception ignored) { senderAvatar = null; }
                    }
                    if (senderAvatar == null) {
                        Object av = m.get("avatarUrl");
                        if (av == null) av = m.get("avatar");
                        if (av instanceof String) senderAvatar = (String) av;
                    }
                    m.put("senderAvatar", senderAvatar);
                } catch (Exception ignored) {
                    m.put("senderAvatar", null);
                }
        }

        return ResponseEntity.ok(messages);
    }

    /**
     * 标记指定消息为已读（由商家后台调用）
     */
    @PostMapping("/messages/mark-read")
    public ResponseEntity<Map<String, Object>> markMessagesAsRead(@RequestBody Map<String, Object> body, HttpServletRequest httpRequest) {
        Long readerId = ((Number) body.get("readerId")).longValue();
        List<Number> messageIds = (List<Number>) body.get("messageIds");
        if (messageIds == null || messageIds.isEmpty()) {
            Map<String, Object> res = new HashMap<>();
            res.put("updatedCount", 0);
            return ResponseEntity.ok(res);
        }
        // Prefer delegating to chat-service so it can update counts and broadcast to websocket clients.
        // If forwarding fails, fall back to a best-effort local update.
        org.springframework.web.client.RestTemplate rt = new org.springframework.web.client.RestTemplate();
        // Use public IP mapped via frp
        String chatServiceUrl = "http://YOUR_SERVER_IP:8086/chat/merchant/messages/read";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        // preserve Authorization header from original request when forwarding
        String auth = httpRequest != null ? httpRequest.getHeader("Authorization") : null;
        if (auth != null) headers.set("Authorization", auth);

        Map<String, Object> req = new HashMap<>();
        // chat-service expects field name 'userId'
        req.put("userId", readerId);
        req.put("messageIds", messageIds);

        HttpEntity<Map<String, Object>> httpEntity = new HttpEntity<>(req, headers);
        try {
            ResponseEntity<Map> resp = rt.exchange(chatServiceUrl, HttpMethod.POST, httpEntity, Map.class);
            if (resp != null && resp.getBody() != null) {
                Map<String, Object> bodyResp = resp.getBody();
                Map<String, Object> res = new HashMap<>();
                // normalize field names
                Object updatedCountObj = bodyResp.getOrDefault("updatedMerchantMessages", bodyResp.get("updatedCount"));
                int updatedCount = 0;
                if (updatedCountObj instanceof Number) updatedCount = ((Number) updatedCountObj).intValue();
                res.put("updatedCount", updatedCount);
                res.putAll(bodyResp);
                return ResponseEntity.status(resp.getStatusCode()).body(res);
            }
        } catch (Exception ex) {
            logger.warn("Forward to chat-service markMerchantMessagesRead failed: {}", ex.getMessage());
        }

        // Fallback: best-effort local update
        String inClause = String.join(",", messageIds.stream().map(Object::toString).toArray(String[]::new));
        String sql = String.format("UPDATE merchant_messages SET is_read = 1, read_at = NOW() WHERE id IN (%s) AND (merchant_user_id = ? OR user_id = ?)", inClause);
        int updated = jdbcTemplate.update(sql, readerId, readerId);
        Map<String, Object> res = new HashMap<>();
        res.put("updatedCount", updated);
        return ResponseEntity.ok(res);
    }

    /**
     * 根据 storeId 查询店铺所属商家用户 user_id（用于移动端或其它服务进行路由）
     */
    @GetMapping("/store/{storeId}/owner")
    public ResponseEntity<Map<String, Object>> getStoreOwner(@PathVariable("storeId") Long storeId) {
        String sql = "SELECT user_id FROM stores WHERE id = ?";
        Long ownerUserId = null;
        try {
            ownerUserId = jdbcTemplate.queryForObject(sql, new Object[]{storeId}, Long.class);
        } catch (Exception e) {
            Map<String, Object> err = new HashMap<>();
            err.put("error", "store_not_found");
            return ResponseEntity.status(404).body(err);
        }
        Map<String, Object> res = new HashMap<>();
        res.put("storeId", storeId);
        // 返回 ownerUserId 供移动端解析真实的商家用户 ID
        res.put("ownerUserId", ownerUserId);
        return ResponseEntity.ok(res);
    }

    /**
     * 获取商家-用户会话的消息（通过 userId 与 merchantUserId）
     * 用于移动端加载历史消息（避免需要先查 sessionId）
     */
    @GetMapping("/merchant/messages")
    public ResponseEntity<List<Map<String, Object>>> getMerchantMessages(@RequestParam("userId") Long userId,
                                                                         @RequestParam("merchantUserId") Long merchantUserId,
                                                                         @RequestParam(value = "limit", defaultValue = "50") int limit,
                                                                         @RequestParam(value = "offset", defaultValue = "0") int offset) {
        String sql = "SELECT id, user_id AS userId, merchant_user_id AS merchantUserId, sender_is_merchant AS senderIsMerchant, " +
                "CASE WHEN sender_is_merchant = 1 THEN merchant_user_id ELSE user_id END AS senderId, " +
                "content, message_type AS messageType, client_message_id AS clientMessageId, image_url AS imageUrl, is_read AS isRead, read_at AS readAt, created_at AS createdAt, updated_at AS updatedAt " +
                "FROM merchant_messages WHERE user_id = ? AND merchant_user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?";
        List<Map<String, Object>> messages = jdbcTemplate.queryForList(sql, userId, merchantUserId, limit, offset);

        // Normalize types
        for (Map<String, Object> m : messages) {
            Object sis = m.get("senderIsMerchant");
            boolean sisBool = false;
            if (sis instanceof Number) sisBool = ((Number) sis).intValue() == 1;
            else if (sis instanceof Boolean) sisBool = (Boolean) sis;
            else if (sis instanceof String) sisBool = "1".equals(sis) || "true".equalsIgnoreCase((String) sis);
            m.put("senderIsMerchant", sisBool);

            Object sid = m.get("senderId");
            if (sid == null) {
                long sId = sisBool ? ((Number) m.getOrDefault("merchantUserId", 0)).longValue() : ((Number) m.getOrDefault("userId", 0)).longValue();
                m.put("senderId", sId);
            } else {
                if (sid instanceof Number) m.put("senderId", ((Number) sid).longValue());
                else {
                    try { m.put("senderId", Long.parseLong(String.valueOf(sid))); } catch (Exception ignored) { m.put("senderId", 0L); }
                }
            }
            // Normalize avatar fields: prefer store.logo_url for merchant senders,
            // fallback to avatarUrl/avatar when logo is unavailable.
            try {
                String senderAvatar = null;
                if (sisBool) {
                    try {
                        String logoSql = "SELECT logo_url FROM stores WHERE user_id = ? OR id = ? LIMIT 1";
                        long muid = merchantUserId.longValue();
                        senderAvatar = jdbcTemplate.queryForObject(logoSql, new Object[]{muid, muid}, String.class);
                    } catch (Exception ignored) { senderAvatar = null; }
                }
                if (senderAvatar == null) {
                    Object av = m.get("avatarUrl");
                    if (av == null) av = m.get("avatar");
                    if (av instanceof String) senderAvatar = (String) av;
                }
                m.put("senderAvatar", senderAvatar);
            } catch (Exception ignored) {
                m.put("senderAvatar", null);
            }
        }

        return ResponseEntity.ok(messages);
    }

    /**
     * 商家后端接收商家界面发送的消息，并转发到 chat-service（app-backend）发送接口以统一持久化与广播。
     */
    @PostMapping("/merchant/send")
    public ResponseEntity<Map<String, Object>> forwardMerchantSend(@RequestBody Map<String, Object> body, HttpServletRequest httpRequest) {
        try {
            if (body.get("senderId") == null || body.get("receiverId") == null || body.get("content") == null) {
                Map<String, Object> err = new HashMap<>();
                err.put("error", "missing_fields");
                return ResponseEntity.badRequest().body(err);
            }

            // 转发到 chat-service 的商家消息接口（更明确的路径，payload 包含 userId 与 merchantUserId）
            org.springframework.web.client.RestTemplate rt = new org.springframework.web.client.RestTemplate();
            // 使用本地 chat-service 地址（开发环境），可替换为配置项
            // chat-service is exposed on host port 8086 (host:container 8086:8084)
            String chatServiceUrl = "http://localhost:8086/chat/merchant/messages";

            Map<String, Object> req = new HashMap<>();
            // 前端发送 senderId=商家用户ID, receiverId=普通用户ID（ChatDetail.vue 调用顺序）
            Long senderId = ((Number) body.get("senderId")).longValue();
            Long receiverId = ((Number) body.get("receiverId")).longValue();
            req.put("userId", receiverId);
            req.put("merchantUserId", senderId);
            req.put("senderIsMerchant", body.getOrDefault("senderIsMerchant", true));
            req.put("actualSenderId", senderId);
            req.put("content", body.get("content"));
            req.put("messageType", body.getOrDefault("messageType", 1));
            req.put("clientMessageId", body.getOrDefault("clientMessageId", null));

            logger.info("Forwarding merchant message to chat-service URL={} payload={}", chatServiceUrl, req);
            // include Authorization header from original request when forwarding
            HttpHeaders headers = new HttpHeaders();
            String auth = httpRequest.getHeader("Authorization");
            if (auth != null) {
                headers.set("Authorization", auth);
            }
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> httpEntity = new HttpEntity<>(req, headers);

            ResponseEntity<Map> resp;
            try {
                resp = rt.exchange(chatServiceUrl, HttpMethod.POST, httpEntity, Map.class);
            } catch (Exception ex) {
                logger.error("Failed to forward to chat-service at {}: {}", chatServiceUrl, ex.getMessage(), ex);
                Map<String, Object> err = new HashMap<>();
                err.put("error", "forward_failed");
                err.put("message", ex.getMessage());
                return ResponseEntity.status(500).body(err);
            }

            // Normalize and enforce STRICT schema before returning to frontend.
            Map<String, Object> respBody = resp.getBody() != null ? resp.getBody() : new HashMap<>();
            Map<String, Object> standardized = new HashMap<>();

            // id
            standardized.put("id", respBody.get("id"));

            // senderId / receiverId
            standardized.put("senderId", respBody.getOrDefault("senderId", respBody.get("sender_id")));
            standardized.put("receiverId", respBody.getOrDefault("receiverId", respBody.get("receiver_id")));

            // senderIsMerchant -> boolean
            Object sim = respBody.getOrDefault("senderIsMerchant", respBody.get("sender_is_merchant"));
            boolean senderIsMerchant = false;
            if (sim instanceof Boolean) senderIsMerchant = (Boolean) sim;
            else if (sim instanceof Number) senderIsMerchant = ((Number) sim).intValue() == 1;
            else if (sim instanceof String) senderIsMerchant = "1".equals(sim) || "true".equalsIgnoreCase((String) sim);
            standardized.put("senderIsMerchant", senderIsMerchant);

            // merchantUserId -> number (long)
            Object muid = respBody.getOrDefault("merchantUserId", respBody.get("merchant_user_id"));
            long merchantUserIdVal = 0L;
            if (muid instanceof Number) merchantUserIdVal = ((Number) muid).longValue();
            else if (muid instanceof String) {
                try { merchantUserIdVal = Long.parseLong((String) muid); } catch (Exception ignored) {}
            }
            standardized.put("merchantUserId", merchantUserIdVal);

            // content / messageType / isRead / timestamps
            standardized.put("content", respBody.get("content"));
            standardized.put("messageType", respBody.getOrDefault("messageType", respBody.get("message_type")));
            standardized.put("isRead", respBody.getOrDefault("isRead", respBody.get("is_read")));
            standardized.put("readAt", respBody.getOrDefault("readAt", respBody.get("read_at")));
            standardized.put("createdAt", respBody.getOrDefault("createdAt", respBody.get("created_at")));
            standardized.put("updatedAt", respBody.getOrDefault("updatedAt", respBody.get("updated_at")));

            // clientMessageId passthrough if present
            standardized.put("clientMessageId", respBody.getOrDefault("clientMessageId", respBody.get("client_message_id")));

            // senderAvatar: prefer stores.logo_url when merchantUserId present; otherwise use respBody avatar
            String senderAvatar = null;
            try {
                if (merchantUserIdVal > 0) {
                    try {
                        String logoSql = "SELECT logo_url FROM stores WHERE user_id = ? OR id = ? LIMIT 1";
                        senderAvatar = jdbcTemplate.queryForObject(logoSql, new Object[]{merchantUserIdVal, merchantUserIdVal}, String.class);
                    } catch (Exception ignored) { senderAvatar = null; }
                }
            } catch (Exception ignored) { senderAvatar = null; }
            if (senderAvatar == null) {
                Object av = respBody.getOrDefault("senderAvatar", respBody.get("sender_avatar"));
                if (av instanceof String) senderAvatar = (String) av;
            }
            standardized.put("senderAvatar", senderAvatar);

            logger.info("chat-service responded with status={}, standardized body={}", resp.getStatusCodeValue(), standardized);
            return ResponseEntity.status(resp.getStatusCode()).body(standardized);
        } catch (Exception e) {
            Map<String, Object> err = new HashMap<>();
            err.put("error", "forward_failed");
            err.put("message", e.getMessage());
            return ResponseEntity.status(500).body(err);
        }
    }
}

