package com.tiktok.user.repository

import com.tiktok.user.entity.Address
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * 收货地址Repository接口
 */
@Repository
interface AddressRepository : JpaRepository<Address, Long> {

    /**
     * 根据用户ID查询所有收货地址
     */
    fun findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId: Long): List<Address>

    /**
     * 根据用户ID和地址ID查询
     */
    fun findByUserIdAndId(userId: Long, id: Long): Address?

    /**
     * 查询用户的默认地址
     */
    fun findByUserIdAndIsDefault(userId: Long, isDefault: Int): Address?

    /**
     * 清除用户的所有默认地址标记
     */
    @Modifying
    @Transactional
    @Query("UPDATE Address a SET a.isDefault = 0 WHERE a.userId = :userId")
    fun clearDefaultByUserId(@Param("userId") userId: Long)

    /**
     * 统计用户收货地址数量
     */
    fun countByUserId(userId: Long): Long

    /**
     * 删除用户指定地址
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM Address a WHERE a.userId = :userId AND a.id = :addressId")
    fun deleteByUserIdAndId(@Param("userId") userId: Long, @Param("addressId") addressId: Long): Int
}
