package com.tiktok.user.controller

import com.tiktok.common.model.ApiResponse
import com.tiktok.user.entity.Report
import com.tiktok.user.repository.ReportRepository
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.*

/**
 * 举报控制器
 */
@Tag(name = "举报管理", description = "用户举报相关接口")
@RestController
@RequestMapping("/reports")
class ReportController(
    private val reportRepository: ReportRepository
) {

    private val logger = LoggerFactory.getLogger(ReportController::class.java)

    /**
     * 举报类型枚举
     */
    object ReportType {
        const val VIDEO = 1       // 视频
        const val USER = 2        // 用户
        const val COMMENT = 3     // 评论
    }

    /**
     * 举报原因枚举
     */
    object ReportReason {
        const val VIOLATION_CONTENT = 1    // 垃圾信息
        const val INFRINGEMENT = 2         // 违法违规
        const val SPAM = 3                  // 色情内容
        const val INAPPROPRIATE = 4         // 暴力内容
        const val OTHER = 5                  // 其他
    }

    /**
     * 提交举报请求
     */
    data class ReportRequest(
        val type: Int,          // 举报类型：1-视频 2-用户 3-评论
        val targetId: Long,     // 被举报对象ID
        val reason: Int,        // 举报原因：1-垃圾信息，2-违法违规，3-色情内容，4-暴力内容，5-其他
        val description: String? = null  // 详细描述
    )

    /**
     * 提交举报
     */
    @Operation(summary = "提交举报", description = "用户举报视频、用户或评论")
    @PostMapping
    fun submitReport(
        @RequestAttribute("userId") userId: Long,
        @RequestBody request: ReportRequest
    ): ApiResponse<Any> {
        logger.info("Submit report: userId=$userId, type=${request.type}, targetId=${request.targetId}, reason=${request.reason}")

        // 参数校验
        if (request.type < 1 || request.type > 3) {
            return ApiResponse.error(400, "无效的举报类型")
        }
        if (request.targetId <= 0) {
            return ApiResponse.error(400, "无效的目标ID")
        }
        if (request.reason < 1 || request.reason > 5) {
            return ApiResponse.error(400, "无效的举报原因")
        }

        // 检查是否重复举报
        if (reportRepository.existsByReporterIdAndTypeAndTargetId(userId, request.type, request.targetId)) {
            return ApiResponse.error(400, "您已经举报过该内容")
        }

        // 创建举报记录
        val report = Report().apply {
            reporterId = userId
            type = request.type
            targetId = request.targetId
            reason = request.reason
            description = request.description
            status = 0  // 待处理
        }

        reportRepository.save(report)

        logger.info("Report submitted successfully: id=${report.id}")
        return ApiResponse.success(message = "举报已提交，我们会尽快处理")
    }

    /**
     * 获取我的举报记录
     */
    @Operation(summary = "获取我的举报记录", description = "获取当前用户的举报历史")
    @GetMapping("/my")
    fun getMyReports(
        @RequestAttribute("userId") userId: Long
    ): ApiResponse<List<Report>> {
        logger.info("Get my reports: userId=$userId")

        val reports = reportRepository.findByReporterId(userId)
        return ApiResponse.success(reports)
    }
}
