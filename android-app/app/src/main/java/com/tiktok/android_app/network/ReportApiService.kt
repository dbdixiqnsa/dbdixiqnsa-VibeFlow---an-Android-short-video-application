package com.tiktok.android_app.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * 举报API服务
 * 处理用户举报相关接口
 */
interface ReportApiService {

    /**
     * 提交举报
     * @param request 举报请求
     */
    @POST("reports")
    suspend fun submitReport(
        @Body request: ReportRequest
    ): Response<ApiResponse<Any>>

    /**
     * 获取我的举报记录
     */
    @GET("reports/my")
    suspend fun getMyReports(): Response<ApiResponse<List<ReportItem>>>
}

/**
 * 举报请求
 */
data class ReportRequest(
    val type: Int,           // 举报类型：1-视频 2-用户 3-评论
    val targetId: Long,      // 被举报对象ID
    val reason: Int,         // 举报原因：1-垃圾信息，2-违法违规，3-色情内容，4-暴力内容，5-其他
    val description: String? = null  // 详细描述
)

/**
 * 举报记录项
 */
data class ReportItem(
    val id: Long,
    val reporterId: Long,
    val type: Int,
    val targetId: Long,
    val reason: Int,
    val description: String?,
    val status: Int?,
    val createdAt: String?
)

/**
 * 举报原因选项
 */
object ReportReason {
    const val VIOLATION_CONTENT = 1    // 垃圾信息
    const val INFRINGEMENT = 2         // 违法违规
    const val SPAM = 3                 // 色情内容
    const val INAPPROPRIATE = 4        // 暴力内容
    const val OTHER = 5                // 其他

    val reasons = listOf(
        VIOLATION_CONTENT to "垃圾信息",
        INFRINGEMENT to "违法违规",
        SPAM to "色情内容",
        INAPPROPRIATE to "暴力内容",
        OTHER to "其他"
    )
}

/**
 * 举报类型
 */
object ReportType {
    const val VIDEO = 1        // 视频
    const val USER = 2         // 用户
    const val COMMENT = 3      // 评论
}
