package com.tiktok.user.service

import com.tiktok.user.dto.AddressRequest
import com.tiktok.user.dto.AddressResponse
import com.tiktok.user.entity.Address
import com.tiktok.user.repository.AddressRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 收货地址服务实现类
 */
@Service
open class AddressService(
    private val addressRepository: AddressRepository
) : IAddressService {

    companion object {
        private val logger = LoggerFactory.getLogger(AddressService::class.java)
    }

    /**
     * 获取用户的收货地址列表
     */
    override fun getAddressesByUserId(userId: Long): List<AddressResponse> {
        logger.debug("Getting addresses for user: userId=$userId")
        return addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(userId)
            .map { convertToResponse(it) }
    }

    /**
     * 获取用户收货地址详情
     */
    override fun getAddressById(userId: Long, addressId: Long): AddressResponse {
        logger.debug("Getting address: userId=$userId, addressId=$addressId")
        val address = addressRepository.findByUserIdAndId(userId, addressId)
            ?: throw com.tiktok.common.exception.ResourceNotFoundException("收货地址不存在")
        return convertToResponse(address)
    }

    /**
     * 添加收货地址
     */
    @Transactional
    override fun addAddress(userId: Long, request: AddressRequest): AddressResponse {
        logger.info("Adding address for user: userId=$userId, recipient=${request.recipient}")

        // 如果设置为默认地址，先清除其他默认地址
        if (request.isDefault) {
            addressRepository.clearDefaultByUserId(userId)
        }

        // 检查是否是第一个地址，如果是则设为默认
        val isFirstAddress = addressRepository.countByUserId(userId) == 0L
        val isDefault = request.isDefault || isFirstAddress

        val address = Address(
            userId = userId,
            recipient = request.recipient,
            phone = request.phone,
            province = request.province,
            city = request.city,
            district = request.district,
            address = request.address,
            postalCode = request.postalCode,
            isDefault = if (isDefault) 1 else 0
        )

        val savedAddress = addressRepository.save(address)
        logger.info("Address added successfully: id=${savedAddress.id}")

        return convertToResponse(savedAddress)
    }

    /**
     * 更新收货地址
     */
    @Transactional
    override fun updateAddress(userId: Long, addressId: Long, request: AddressRequest): AddressResponse {
        logger.info("Updating address: userId=$userId, addressId=$addressId")

        val address = addressRepository.findByUserIdAndId(userId, addressId)
            ?: throw com.tiktok.common.exception.ResourceNotFoundException("收货地址不存在")

        // 如果设置为默认地址，先清除其他默认地址
        if (request.isDefault && address.isDefault != 1) {
            addressRepository.clearDefaultByUserId(userId)
        }

        address.recipient = request.recipient
        address.phone = request.phone
        address.province = request.province
        address.city = request.city
        address.district = request.district
        address.address = request.address
        address.postalCode = request.postalCode
        address.isDefault = if (request.isDefault) 1 else 0

        val savedAddress = addressRepository.save(address)
        logger.info("Address updated successfully: id=${savedAddress.id}")

        return convertToResponse(savedAddress)
    }

    /**
     * 删除收货地址
     */
    @Transactional
    override fun deleteAddress(userId: Long, addressId: Long) {
        logger.info("Deleting address: userId=$userId, addressId=$addressId")

        val address = addressRepository.findByUserIdAndId(userId, addressId)
            ?: throw com.tiktok.common.exception.ResourceNotFoundException("收货地址不存在")

        addressRepository.delete(address)
        logger.info("Address deleted successfully: id=$addressId")
    }

    /**
     * 设置默认收货地址
     */
    @Transactional
    override fun setDefaultAddress(userId: Long, addressId: Long): AddressResponse {
        logger.info("Setting default address: userId=$userId, addressId=$addressId")

        val address = addressRepository.findByUserIdAndId(userId, addressId)
            ?: throw com.tiktok.common.exception.ResourceNotFoundException("收货地址不存在")

        // 清除其他默认地址
        addressRepository.clearDefaultByUserId(userId)

        // 设置当前地址为默认
        address.isDefault = 1
        val savedAddress = addressRepository.save(address)

        logger.info("Default address set successfully: id=$addressId")
        return convertToResponse(savedAddress)
    }

    /**
     * 转换实体为响应DTO
     */
    private fun convertToResponse(address: Address): AddressResponse {
        return AddressResponse(
            id = address.id,
            userId = address.userId,
            recipient = address.recipient,
            phone = address.phone,
            province = address.province,
            city = address.city,
            district = address.district,
            address = address.address,           // 详细地址（单独字段）
            fullAddress = address.getFullAddress(),  // 完整地址（省市区+详细地址）
            postalCode = address.postalCode,
            isDefault = address.isDefault == 1,
            createdAt = address.createdAt.toString(),
            updatedAt = address.updatedAt.toString()
        )
    }
}
