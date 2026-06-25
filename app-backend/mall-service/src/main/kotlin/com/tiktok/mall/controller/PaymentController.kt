package com.tiktok.mall.controller

import com.tiktok.mall.service.PaymentService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * 支付控制器（mock）
 */
@RestController
@RequestMapping("/api/v1/mall/payments")
class PaymentController(private val paymentService: PaymentService) {

    @PostMapping("/{orderId}/mock")
    fun mockPay(
        @PathVariable orderId: Long,
        @RequestParam(required = false) alipayTradeNo: String? = null
    ): ResponseEntity<Any> {
        val payment = paymentService.mockPay(orderId, alipayTradeNo)
        return ResponseEntity.ok(payment)
    }
}

