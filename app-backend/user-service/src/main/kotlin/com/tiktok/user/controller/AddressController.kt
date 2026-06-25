package com.tiktok.user.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.user.dto.AddressRequest
import com.tiktok.user.dto.AddressResponse
import com.tiktok.user.service.IAddressService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import javax.validation.Valid

/**
 * 收货地址控制器
 */
@Tag(name = "收货地址管理", description = "用户收货地址的增删改查接口")
@RestController
@RequestMapping("/users/addresses")
class AddressController(
    private val addressService: IAddressService
) {

    private val logger = LoggerFactory.getLogger(AddressController::class.java)

    /**
     * 获取用户的收货地址列表
     */
    @Operation(summary = "获取收货地址列表", description = "获取当前登录用户的所有收货地址")
    @GetMapping
    fun getAddresses(
        @RequestAttribute("userId") userId: Long
    ): ApiResponse<List<AddressResponse>> {
        logger.info("Get addresses request: userId=$userId")
        val addresses = addressService.getAddressesByUserId(userId)
        return ApiResponse.success(addresses)
    }

    /**
     * 获取收货地址详情
     */
    @Operation(summary = "获取收货地址详情", description = "获取指定收货地址的详细信息")
    @GetMapping("/{addressId}")
    fun getAddress(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "地址ID") @PathVariable addressId: Long
    ): ApiResponse<AddressResponse> {
        logger.info("Get address detail request: userId=$userId, addressId=$addressId")
        val address = addressService.getAddressById(userId, addressId)
        return ApiResponse.success(address)
    }

    /**
     * 添加收货地址
     */
    @Operation(summary = "添加收货地址", description = "添加新的收货地址")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun addAddress(
        @RequestAttribute("userId") userId: Long,
        @Valid @RequestBody request: AddressRequest
    ): ApiResponse<AddressResponse> {
        logger.info("Add address request: userId=$userId, recipient=${request.recipient}")
        val address = addressService.addAddress(userId, request)
        return ApiResponse.success(address, "添加成功")
    }

    /**
     * 更新收货地址
     */
    @Operation(summary = "更新收货地址", description = "更新指定的收货地址信息")
    @PutMapping("/{addressId}")
    fun updateAddress(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "地址ID") @PathVariable addressId: Long,
        @Valid @RequestBody request: AddressRequest
    ): ApiResponse<AddressResponse> {
        logger.info("Update address request: userId=$userId, addressId=$addressId")
        val address = addressService.updateAddress(userId, addressId, request)
        return ApiResponse.success(address, "更新成功")
    }

    /**
     * 删除收货地址
     */
    @Operation(summary = "删除收货地址", description = "删除指定的收货地址")
    @DeleteMapping("/{addressId}")
    fun deleteAddress(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "地址ID") @PathVariable addressId: Long
    ): ApiResponse<Any> {
        logger.info("Delete address request: userId=$userId, addressId=$addressId")
        addressService.deleteAddress(userId, addressId)
        return ApiResponse.success(message = "删除成功")
    }

    /**
     * 设置默认收货地址
     */
    @Operation(summary = "设置默认收货地址", description = "将指定收货地址设为默认地址")
    @PutMapping("/{addressId}/default")
    fun setDefaultAddress(
        @RequestAttribute("userId") userId: Long,
        @Parameter(description = "地址ID") @PathVariable addressId: Long
    ): ApiResponse<AddressResponse> {
        logger.info("Set default address request: userId=$userId, addressId=$addressId")
        val address = addressService.setDefaultAddress(userId, addressId)
        return ApiResponse.success(address, "设置成功")
    }
}
