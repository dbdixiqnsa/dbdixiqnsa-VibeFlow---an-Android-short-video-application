package com.tiktok.merchant.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;

    public JwtAuthenticationFilter(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        // 跳过认证相关的API路径
        String requestURI = request.getRequestURI();
        System.out.println("JwtAuthenticationFilter - Request URI: " + requestURI);

        if (requestURI.startsWith("/api/auth/")) {
            System.out.println("JwtAuthenticationFilter - Skipping auth for: " + requestURI);
            chain.doFilter(request, response);
            return;
        }

        final String requestTokenHeader = request.getHeader("Authorization");

        String username = null;
        String jwtToken = null;

        // JWT Token is in the form "Bearer token". Remove Bearer word and get only the Token
        if (requestTokenHeader != null && requestTokenHeader.startsWith("Bearer ")) {
            jwtToken = requestTokenHeader.substring(7);
            logger.debug("Received JWT token: " + jwtToken.substring(0, Math.min(20, jwtToken.length())) + "...");
            try {
                username = jwtUtil.getUserIdFromToken(jwtToken).toString();
                logger.debug("Parsed username from token: " + username);

                // 调试storeId
                Long storeId = jwtUtil.getStoreIdFromToken(jwtToken);
                logger.debug("Parsed storeId from token: " + storeId);

                // 调试完整claims
                Map<String, Object> claims = jwtUtil.getClaimsFromToken(jwtToken);
                if (claims != null) {
                    logger.debug("Token claims: " + claims.toString());
                }
            } catch (Exception e) {
                logger.warn("Unable to get JWT Token or JWT Token has expired: " + e.getMessage());
            }
        } else {
            logger.warn("JWT Token does not begin with Bearer String. Header: " + requestTokenHeader);
        }

        // Once we get the token validate it.
        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            if (jwtUtil.validateToken(jwtToken)) {
                // Set authentication - token验证通过就设置认证，后续业务逻辑中再验证storeId
                List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                authorities.add(new SimpleGrantedAuthority("ROLE_USER"));

                UsernamePasswordAuthenticationToken authenticationToken =
                    new UsernamePasswordAuthenticationToken(username, null, authorities);
                authenticationToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authenticationToken);
                System.out.println("Authentication set for user: " + username + ", authorities: " + authorities);
            }
        }

        // 检查最终的认证状态
        System.out.println("Final authentication: " + SecurityContextHolder.getContext().getAuthentication());
        chain.doFilter(request, response);
    }
}