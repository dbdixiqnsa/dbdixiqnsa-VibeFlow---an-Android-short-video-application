package com.tiktok.mall.repository

import com.tiktok.mall.model.BkAdminUser
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface BkAdminUserRepository : JpaRepository<BkAdminUser, Long> {
    fun findByUsername(username: String): BkAdminUser?
}

