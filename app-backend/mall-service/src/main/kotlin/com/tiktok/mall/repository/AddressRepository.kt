package com.tiktok.mall.repository

import com.tiktok.mall.entity.Address
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface AddressRepository : JpaRepository<Address, Long> {
    fun findByUserId(userId: Long): List<Address>
    fun findByUserIdAndIsDefault(userId: Long, isDefault: Int): Address?
}
