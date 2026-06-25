package com.tiktok.user.service

import com.tiktok.user.dto.AddressRequest
import com.tiktok.user.dto.AddressResponse
import com.tiktok.common.exception.ResourceNotFoundException
import com.tiktok.common.exception.AuthenticationException

/**
 * 收货地址服务接口
 */
interface IAddressService {

    /**
     * 获取用户的收货地址列表
     */
    fun getAddressesByUserId(userId: Long): List<AddressResponse>

    /**
     * 获取用户收货地址详情
     */
    fun getAddressById(userId: Long, addressId: Long): AddressResponse

    /**
     * 添加收货地址
     */
    fun addAddress(userId: Long, request: AddressRequest): AddressResponse

    /**
     * 更新收货地址
     */
    fun updateAddress(userId: Long, addressId: Long, request: AddressRequest): AddressResponse

    /**
     * 删除收货地址
     */
    fun deleteAddress(userId: Long, addressId: Long)

    /**
     * 设置默认收货地址
     */
    fun setDefaultAddress(userId: Long, addressId: Long): AddressResponse
}
