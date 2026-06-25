package com.tiktok.android_app.model

/**
 * 统一API响应格式
 */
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
    }

    fun isSuccess(): Boolean = code == 200
}
