package com.tiktok.user.security

import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.GrantedAuthority

/**
 * JWT认证令牌
 */
class JwtAuthenticationToken(
    private val userId: Long,
    private val username: String,
    private val token: String,
    authorities: Collection<GrantedAuthority>
) : AbstractAuthenticationToken(authorities) {

    init {
        super.setAuthenticated(true)
    }

    override fun getCredentials(): Any {
        return token
    }

    override fun getPrincipal(): Any {
        return userId
    }

    override fun getName(): String {
        return username
    }

    fun getUserId(): Long {
        return userId
    }

    fun getToken(): String {
        return token
    }
}
