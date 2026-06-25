package com.tiktok.merchant.config;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Component
public class JwtUtil {

    @Value("${app.jwt.secret:changeit}")
    private String jwtSecret;

    @Value("${app.jwt.expiration-ms:86400000}")
    private long jwtExpirationMs;

    private Key key() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes());
    }

    public String generateToken(Long userId, Long storeId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("storeId", storeId);
        Date now = new Date();
        Date exp = new Date(now.getTime() + jwtExpirationMs);
        return Jwts.builder()
                .setClaims(claims)
                .setIssuedAt(now)
                .setExpiration(exp)
                .signWith(key(), SignatureAlgorithm.HS256)
                .compact();
    }

    public Map<String, Object> getClaimsFromToken(String token) {
        try {
            return Jwts.parserBuilder()
                    .setSigningKey(key())
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (Exception e) {
            return null;
        }
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parserBuilder()
                .setSigningKey(key())
                .build()
                .parseClaimsJws(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public Long getUserIdFromToken(String token) {
        Map<String, Object> claims = getClaimsFromToken(token);
        if (claims != null) {
            // 首先尝试从userId字段获取（兼容旧格式）
            Object userIdObj = claims.get("userId");
            if (userIdObj != null && userIdObj instanceof Number) {
                return ((Number) userIdObj).longValue();
            }
            // 如果没有userId字段，尝试从sub字段获取（user-service格式）
            Object subObj = claims.get("sub");
            if (subObj != null && subObj instanceof Number) {
                return ((Number) subObj).longValue();
            }
            // 如果sub是字符串类型，尝试转换
            if (subObj != null && subObj instanceof String) {
                try {
                    return Long.parseLong((String) subObj);
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return null;
    }

    public Long getStoreIdFromToken(String token) {
        Map<String, Object> claims = getClaimsFromToken(token);
        if (claims != null) {
            Object storeIdObj = claims.get("storeId");
            if (storeIdObj != null && storeIdObj instanceof Number) {
                return ((Number) storeIdObj).longValue();
            }
        }
        return null;
    }
}

