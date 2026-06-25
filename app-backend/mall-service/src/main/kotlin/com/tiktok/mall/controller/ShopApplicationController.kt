package com.tiktok.mall.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.mall.model.ShopApplication
import com.tiktok.mall.model.ShopApplicationDocument
import com.tiktok.mall.service.ShopApplicationService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/**
 * 开店申请控制器（简化）：提供用户提交与管理员审批接口
 */
@RestController
@RequestMapping("/api/v1/mall/applications")
class ShopApplicationController(
    private val shopApplicationService: ShopApplicationService
) {

    @PostMapping("")
    fun submitApplication(@RequestBody request: Map<String, Any>): ResponseEntity<ApiResponse<Map<String, Long>>> {
        // 校验 userId
        val userIdObj = request["userId"] ?: return ResponseEntity.badRequest().body(ApiResponse.error<Map<String, Long>>(400, "userId is required"))
        val userId = try {
            (userIdObj as Number).toLong()
        } catch (e: Exception) {
            return ResponseEntity.badRequest().body(ApiResponse.error<Map<String, Long>>(400, "userId must be a valid number"))
        }
        if (userId <= 0) {
            return ResponseEntity.badRequest().body(ApiResponse.error<Map<String, Long>>(400, "userId must be greater than 0"))
        }

        val merchantType = request["merchantType"] as? String ?: "INDIVIDUAL"
        val storeName = request["storeName"] as? String
        val contactName = request["contactName"] as? String
        val contactPhone = request["contactPhone"] as? String
        val contactEmail = request["contactEmail"] as? String
        val businessLicenseNo = request["businessLicenseNo"] as? String
        val legalPersonId = request["legalPersonId"] as? String

        val app = ShopApplication(
            userId = userId,
            merchantType = merchantType,
            storeName = storeName,
            contactName = contactName,
            contactPhone = contactPhone,
            contactEmail = contactEmail,
            businessLicenseNo = businessLicenseNo,
            legalPersonId = legalPersonId
        )

        val docsRaw = request["documents"] as? List<Map<String, Any>> ?: emptyList()
        val docs = docsRaw.map { d ->
            ShopApplicationDocument(
                applicationId = 0,
                docType = d["docType"] as? String,
                url = d["url"] as? String ?: "",
                filename = d["filename"] as? String
            )
        }

        try {
            val saved = shopApplicationService.submitApplication(app, docs)
            return ResponseEntity.ok(ApiResponse.success(mapOf("id" to saved.id)))
        } catch (e: Exception) {
            return ResponseEntity.status(500).body(ApiResponse.error<Map<String, Long>>(500, "提交申请失败: ${e.message}"))
        }
    }

    @GetMapping("/{id}")
    fun getApplication(@PathVariable id: Long): ResponseEntity<Any> {
        val app = shopApplicationService.getApplication(id) ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(app)
    }

    @GetMapping("/user/{userId}")
    fun getUserApplications(@PathVariable userId: Long): ResponseEntity<ApiResponse<List<ShopApplication>>> {
        try {
            val applications = shopApplicationService.listByUser(userId)
            return ResponseEntity.ok(ApiResponse.success(applications))
        } catch (e: Exception) {
            return ResponseEntity.status(500).body(ApiResponse.error<List<ShopApplication>>(500, "查询申请失败: ${e.message}"))
        }
    }

    @PostMapping("/{applicationId}/resubmit")
    fun resubmitApplication(@PathVariable applicationId: Long, @RequestBody request: Map<String, Any>): ResponseEntity<ApiResponse<ShopApplication>> {
        val userIdObj = request["userId"] ?: return ResponseEntity.badRequest().body(ApiResponse.error<ShopApplication>(400, "userId is required"))
        val userId = try {
            (userIdObj as Number).toLong()
        } catch (e: Exception) {
            return ResponseEntity.badRequest().body(ApiResponse.error<ShopApplication>(400, "userId must be a valid number"))
        }

        try {
            val updatedApplication = shopApplicationService.resubmitApplication(userId, applicationId)
            if (updatedApplication == null) {
                return ResponseEntity.status(404).body(ApiResponse.error<ShopApplication>(404, "申请不存在或不符合重新提交条件"))
            }
            return ResponseEntity.ok(ApiResponse.success(updatedApplication))
        } catch (e: Exception) {
            return ResponseEntity.status(500).body(ApiResponse.error<ShopApplication>(500, "重新提交申请失败: ${e.message}"))
        }
    }

    /**
     * 获取申请详情（含文档列表）
     */
    @GetMapping("/{applicationId}/detail")
    fun getApplicationDetail(@PathVariable applicationId: Long): ResponseEntity<ApiResponse<Map<String, Any>>> {
        val result = shopApplicationService.getApplicationWithDocuments(applicationId)
            ?: return ResponseEntity.status(404).body(ApiResponse.error<Map<String, Any>>(404, "申请不存在"))
        val (app, docs) = result
        val data = mapOf(
            "application" to app,
            "documents" to docs
        )
        return ResponseEntity.ok(ApiResponse.success(data))
    }

    /**
     * 更新申请资料（修改表单字段 + 替换图片）
     * 仅允许 REJECTED 状态的申请被修改
     */
    @PutMapping("/{applicationId}")
    fun updateApplication(@PathVariable applicationId: Long, @RequestBody request: Map<String, Any>): ResponseEntity<ApiResponse<ShopApplication>> {
        val userIdObj = request["userId"] ?: return ResponseEntity.badRequest().body(ApiResponse.error<ShopApplication>(400, "userId is required"))
        val userId = try {
            (userIdObj as Number).toLong()
        } catch (e: Exception) {
            return ResponseEntity.badRequest().body(ApiResponse.error<ShopApplication>(400, "userId must be a valid number"))
        }

        val merchantType = request["merchantType"] as? String ?: "INDIVIDUAL"
        val storeName = request["storeName"] as? String
        val contactName = request["contactName"] as? String
        val contactPhone = request["contactPhone"] as? String
        val contactEmail = request["contactEmail"] as? String
        val businessLicenseNo = request["businessLicenseNo"] as? String
        val legalPersonId = request["legalPersonId"] as? String

        val appUpdate = ShopApplication(
            userId = userId,
            merchantType = merchantType,
            storeName = storeName,
            contactName = contactName,
            contactPhone = contactPhone,
            contactEmail = contactEmail,
            businessLicenseNo = businessLicenseNo,
            legalPersonId = legalPersonId
        )

        val docsRaw = request["documents"] as? List<Map<String, Any>> ?: emptyList()
        val docs = docsRaw.map { d ->
            ShopApplicationDocument(
                applicationId = 0,
                docType = d["docType"] as? String,
                url = d["url"] as? String ?: "",
                filename = d["filename"] as? String
            )
        }

        try {
            val updated = shopApplicationService.updateApplication(applicationId, appUpdate, docs)
                ?: return ResponseEntity.status(400).body(ApiResponse.error<ShopApplication>(400, "申请不存在或当前状态不允许修改"))
            return ResponseEntity.ok(ApiResponse.success(updated))
        } catch (e: Exception) {
            return ResponseEntity.status(500).body(ApiResponse.error<ShopApplication>(500, "更新申请失败: ${e.message}"))
        }
    }
}

@RestController
@RequestMapping("/api/v1/bk/admin/applications")
class BkShopApplicationAdminController(
    private val shopApplicationService: ShopApplicationService
) {

    @PostMapping("/{id}/review")
    fun reviewApplication(@PathVariable id: Long, @RequestBody body: Map<String, Any>): ResponseEntity<Any> {
        val toStatus = body["toStatus"] as? String ?: return ResponseEntity.badRequest().body("missing toStatus")
        val operatorAdminId = (body["operatorAdminId"] as? Number)?.toLong()
        val reason = body["reason"] as? String
        val updated = shopApplicationService.adminReview(id, toStatus, operatorAdminId, reason) ?: return ResponseEntity.notFound().build()
        // 这里应写入 bk_shop_application_status_history 表，Service 已写入历史并在通过时创建店铺
        return ResponseEntity.ok(updated)
    }
}

