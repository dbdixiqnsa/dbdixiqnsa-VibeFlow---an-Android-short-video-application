package com.tiktok.common.model

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * 统一API响应格式
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ApiResponse<T>(
    val code: Int,
    val message: String,
    val data: T? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        // 成功响应
        fun <T> success(data: T? = null, message: String = "操作成功"): ApiResponse<T> {
            return ApiResponse(200, message, data)
        }

        // 失败响应
        fun <T> error(code: Int, message: String, data: T? = null): ApiResponse<T> {
            return ApiResponse(code, message, data)
        }

        // 失败响应（仅传消息，默认错误码500）
        fun <T> error(message: String): ApiResponse<T> {
            return ApiResponse(500, message, null)
        }

        // 通用错误响应
        fun <T> errorResp(message: String): ApiResponse<T> {
            return ApiResponse(500, message, null)
        }

        // 参数错误 - 泛型版本
        fun <T> badRequest(message: String = "请求参数错误"): ApiResponse<T> {
            return ApiResponse(400, message, null)
        }

        // 未授权 - 泛型版本
        fun <T> unauthorized(message: String = "未授权访问"): ApiResponse<T> {
            return ApiResponse(401, message, null)
        }

        // 禁止访问 - 泛型版本
        fun <T> forbidden(message: String = "禁止访问"): ApiResponse<T> {
            return ApiResponse(403, message, null)
        }

        // 资源不存在 - 泛型版本
        fun <T> notFound(message: String = "资源不存在"): ApiResponse<T> {
            return ApiResponse(404, message, null)
        }

        // 请求过于频繁 - 泛型版本
        fun <T> tooManyRequests(message: String = "请求过于频繁"): ApiResponse<T> {
            return ApiResponse(429, message, null)
        }
    }
}

/**
 * 分页响应格式
 */
data class PageResponse<T>(
    val items: List<T>,
    val total: Long,
    val page: Int,
    val pageSize: Int,
    val hasMore: Boolean
) {
    companion object {
        fun <T> of(items: List<T>, total: Long, page: Int, pageSize: Int): PageResponse<T> {
            val hasMore = (page + 1) * pageSize < total
            return PageResponse(items, total, page, pageSize, hasMore)
        }
    }
}
