package com.tiktok.android_app.network

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.PUT

interface ShopApiService {

    @Multipart
    @POST("mall/applications/upload")
    suspend fun uploadApplicationFile(@Part file: MultipartBody.Part): Response<ApiResponse<Map<String, String>>>

    @POST("mall/applications")
    suspend fun submitApplication(@Body request: SubmitApplicationRequest): Response<ApiResponse<Map<String, Long>>>

    @GET("mall/applications/user/{userId}")
    suspend fun getUserApplications(@Path("userId") userId: Long): Response<ApiResponse<List<ShopApplication>>>

    @POST("mall/applications/{applicationId}/resubmit")
    suspend fun resubmitApplication(@Path("applicationId") applicationId: Long, @Body request: ResubmitApplicationRequest): Response<ApiResponse<ShopApplication>>

    @GET("mall/applications/{applicationId}")
    suspend fun getApplicationDetail(@Path("applicationId") applicationId: Long): Response<ApiResponse<ApplicationDetailResponse>>

    @PUT("mall/applications/{applicationId}")
    suspend fun updateApplication(@Path("applicationId") applicationId: Long, @Body request: SubmitApplicationRequest): Response<ApiResponse<ShopApplication>>

    // 获取申请详情（含文档列表），返回 Map 格式便于 Android 端灵活解析
    @GET("mall/applications/{applicationId}/detail")
    suspend fun getApplicationDetailAlt(@Path("applicationId") applicationId: Long): Response<ApiResponse<Map<String, Any>>>
}

/**
 * 提交申请请求
 */
data class SubmitApplicationRequest(
    val userId: Long,
    val merchantType: String,
    val storeName: String,
    val contactName: String,
    val contactPhone: String,
    val contactEmail: String? = null,
    val businessLicenseNo: String? = null,
    val legalPersonId: String? = null,
    val documents: List<Map<String, Any>> = emptyList()
)

/**
 * 重新提交申请请求
 */
data class ResubmitApplicationRequest(
    val userId: Long
)

/**
 * 开店申请实体
 */
data class ShopApplication(
    val id: Long = 0,
    val userId: Long = 0,
    val merchantType: String = "INDIVIDUAL",
    val storeName: String? = null,
    val contactName: String? = null,
    val contactPhone: String? = null,
    val contactEmail: String? = null,
    val businessLicenseNo: String? = null,
    val legalPersonId: String? = null,
    val status: String = "SUBMITTED",
    val rejectionReason: String? = null,
    val assignedReviewerId: Long? = null,
    val submittedAt: String? = null,
    val reviewedAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

/**
 * 申请文档实体（用于回显已有图片）
 */
data class ShopApplicationDocument(
    val id: Long = 0,
    val applicationId: Long = 0,
    val docType: String? = null,
    val url: String? = null,
    val filename: String? = null,
    val uploadedAt: String? = null
)

/**
 * 申请详情响应（包含申请信息和文档列表）
 */
data class ApplicationDetailResponse(
    val application: ShopApplication,
    val documents: List<ShopApplicationDocument>
)
