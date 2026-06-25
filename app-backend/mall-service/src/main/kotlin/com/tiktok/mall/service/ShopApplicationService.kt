package com.tiktok.mall.service

import com.tiktok.mall.model.ShopApplication
import com.tiktok.mall.model.ShopApplicationDocument
import com.tiktok.mall.repository.ShopApplicationRepository
import com.tiktok.mall.repository.ShopApplicationDocumentRepository
import com.tiktok.mall.repository.BkAdminUserRepository
import com.tiktok.mall.repository.BkShopApplicationStatusHistoryRepository
import com.tiktok.mall.repository.StoreRepository
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class ShopApplicationService(
    private val applicationRepository: ShopApplicationRepository,
    private val documentRepository: ShopApplicationDocumentRepository,
    private val adminUserRepository: BkAdminUserRepository,
    private val historyRepository: BkShopApplicationStatusHistoryRepository,
    private val storeRepository: StoreRepository
) {

    fun submitApplication(app: ShopApplication, documents: List<ShopApplicationDocument>): ShopApplication {
        val now = LocalDateTime.now()
        // set timestamps
        app.submittedAt = now
        app.createdAt = now
        app.updatedAt = now

        val saved = applicationRepository.save(app)
        documents.forEach { d ->
            val docToSave = d.copy(applicationId = saved.id, uploadedAt = now)
            documentRepository.save(docToSave)
        }
        return saved
    }

    fun getApplication(id: Long): ShopApplication? = applicationRepository.findById(id).orElse(null)

    /**
     * 获取申请详情（含文档列表）
     */
    fun getApplicationWithDocuments(id: Long): Pair<ShopApplication, List<ShopApplicationDocument>>? {
        val app = applicationRepository.findById(id).orElse(null) ?: return null
        val docs = documentRepository.findByApplicationId(id)
        return Pair(app, docs)
    }

    fun listByUser(userId: Long): List<ShopApplication> = applicationRepository.findByUserId(userId)

    fun resubmitApplication(userId: Long, applicationId: Long): ShopApplication? {
        val appOpt = applicationRepository.findById(applicationId)
        if (!appOpt.isPresent) return null

        val app = appOpt.get()

        // 检查申请是否属于该用户且状态为拒绝
        if (app.userId != userId || app.status != "REJECTED") {
            return null
        }

        // 重置为提交状态
        app.status = "SUBMITTED"
        app.rejectionReason = null
        app.assignedReviewerId = null
        app.reviewedAt = null
        app.submittedAt = LocalDateTime.now()
        app.updatedAt = LocalDateTime.now()

        val savedApp = applicationRepository.save(app)

        // 写入审批历史
        val history = com.tiktok.mall.model.BkShopApplicationStatusHistory(
            applicationId = savedApp.id,
            operatorAdminId = null, // 用户重新提交，没有管理员ID
            fromStatus = "REJECTED",
            toStatus = "SUBMITTED",
            reason = "用户重新提交申请",
            createdAt = LocalDateTime.now() // 显式设置创建时间
        )
        historyRepository.save(history)

        return savedApp
    }

    fun adminReview(applicationId: Long, toStatus: String, operatorAdminId: Long?, reason: String?): ShopApplication? {
        val appOpt = applicationRepository.findById(applicationId)
        if (!appOpt.isPresent) return null
        val app = appOpt.get()
        val fromStatus = app.status
        app.status = toStatus
        app.rejectionReason = if (toStatus == "REJECTED") reason else null
        app.reviewedAt = LocalDateTime.now()
        app.assignedReviewerId = operatorAdminId
        app.updatedAt = LocalDateTime.now()
        val savedApp = applicationRepository.save(app)

        // 写入审批历史
        val history = com.tiktok.mall.model.BkShopApplicationStatusHistory(
            applicationId = savedApp.id,
            operatorAdminId = operatorAdminId,
            fromStatus = fromStatus,
            toStatus = toStatus,
            reason = reason,
            createdAt = LocalDateTime.now() // 显式设置创建时间
        )
        historyRepository.save(history)

        // 若通过，创建店铺记录
        if (toStatus == "APPROVED") {
            val storeName = savedApp.storeName ?: "店铺_${savedApp.userId}_${savedApp.id}"
            val store = com.tiktok.mall.model.Store(
                applicationId = savedApp.id,
                userId = savedApp.userId,
                name = storeName
            )
            storeRepository.save(store)
        }

        return savedApp
    }

    /**
     * 更新申请资料（仅允许 REJECTED 状态的申请被修改）
     * 用户可修改表单字段，并可重新上传图片替换原有文档
     */
    fun updateApplication(applicationId: Long, appUpdate: ShopApplication, newDocuments: List<ShopApplicationDocument>): ShopApplication? {
        val appOpt = applicationRepository.findById(applicationId)
        if (!appOpt.isPresent) return null

        val existingApp = appOpt.get()
        // 仅允许修改被拒绝的申请
        if (existingApp.status != "REJECTED") {
            return null
        }

        val now = LocalDateTime.now()

        // 使用 copy() 创建新实例（避免 val 字段不可重赋值的问题）
        val updatedApp = existingApp.copy(
            merchantType = appUpdate.merchantType ?: existingApp.merchantType,
            storeName = appUpdate.storeName ?: existingApp.storeName,
            contactName = appUpdate.contactName ?: existingApp.contactName,
            contactPhone = appUpdate.contactPhone ?: existingApp.contactPhone,
            contactEmail = appUpdate.contactEmail ?: existingApp.contactEmail,
            businessLicenseNo = appUpdate.businessLicenseNo ?: existingApp.businessLicenseNo,
            legalPersonId = appUpdate.legalPersonId ?: existingApp.legalPersonId,
            // 重置为提交状态
            status = "SUBMITTED",
            rejectionReason = null,
            assignedReviewerId = null,
            reviewedAt = null,
            submittedAt = now,
            updatedAt = now
        )

        val savedApp = applicationRepository.save(updatedApp)

        // 删除原有文档
        val existingDocs = documentRepository.findByApplicationId(applicationId)
        documentRepository.deleteAll(existingDocs)

        // 保存新文档
        newDocuments.forEach { d ->
            val docToSave = d.copy(applicationId = savedApp.id, uploadedAt = now)
            documentRepository.save(docToSave)
        }

        // 写入审批历史（REJECTED -> SUBMITTED）
        val history = com.tiktok.mall.model.BkShopApplicationStatusHistory(
            applicationId = savedApp.id,
            operatorAdminId = null,
            fromStatus = "REJECTED",
            toStatus = "SUBMITTED",
            reason = "用户修改申请资料后重新提交",
            createdAt = now
        )
        historyRepository.save(history)

        return savedApp
    }
}

