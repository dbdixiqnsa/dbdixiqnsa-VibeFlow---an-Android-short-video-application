package com.tiktok.android_app.utils

import android.content.Context
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.network.ApiResponse

/**
 * 注册错误处理工具类
 * 根据不同的错误类型显示相应的用户友好的提示信息
 */
object RegistrationErrorHandler {

    /**
     * 处理注册错误
     * @param context 上下文
     * @param response API响应 (可能为null)
     * @param defaultMessage 默认错误消息
     */
    fun handleRegistrationError(context: Context, response: ApiResponse<*>?, defaultMessage: String = "注册失败") {
        val message = response?.message ?: defaultMessage
        val userFriendlyMessage = getUserFriendlyMessage(message)
        UnifiedToast.showError(context, userFriendlyMessage, ColorTheme.BLUE)
    }

    /**
     * 处理注册错误 (直接传入错误消息)
     * @param context 上下文
     * @param errorMessage 错误消息
     */
    fun handleRegistrationError(context: Context, errorMessage: String) {
        val userFriendlyMessage = getUserFriendlyMessage(errorMessage)
        UnifiedToast.showError(context, userFriendlyMessage, ColorTheme.BLUE)
    }

    /**
     * 处理网络异常
     * @param context 上下文
     * @param exception 异常
     */
    fun handleNetworkError(context: Context, exception: Exception?) {
        val message = when {
            exception?.message?.contains("timeout", ignoreCase = true) == true -> "网络连接超时，请检查网络后重试"
            exception?.message?.contains("connect", ignoreCase = true) == true -> "网络连接失败，请检查网络设置"
            else -> "网络错误，请稍后重试"
        }
        UnifiedToast.showError(context, message, ColorTheme.BLUE)
    }

    /**
     * 将后端错误消息转换为用户友好的提示
     * @param backendMessage 后端返回的错误消息
     * @return 用户友好的提示消息
     */
    private fun getUserFriendlyMessage(backendMessage: String): String {
        return when {
            // 用户名相关错误
            backendMessage.contains("用户名") && backendMessage.contains("已存在") -> {
                "用户名已存在"
            }

            // 邮箱相关错误
            backendMessage.contains("邮箱") && backendMessage.contains("已被注册") -> {
                "邮箱已被注册"
            }

            // 手机号相关错误
            backendMessage.contains("手机号") && backendMessage.contains("已被注册") -> {
                "手机号已被注册"
            }

            // 密码相关错误
            backendMessage.contains("密码") && backendMessage.contains("错误") -> {
                "密码错误，请检查后重新输入"
            }

            // 验证码相关错误
            backendMessage.contains("验证码") -> {
                when {
                    backendMessage.contains("过期") -> "验证码已过期，请重新获取"
                    backendMessage.contains("错误") -> "验证码错误，请检查后重新输入"
                    else -> "验证码验证失败，请重新获取"
                }
            }

            // 参数校验错误
            backendMessage.contains("不能为空") -> {
                "请填写完整的注册信息"
            }

            backendMessage.contains("格式") && backendMessage.contains("不正确") -> {
                "请输入正确格式的信息"
            }

            backendMessage.contains("长度") -> {
                "输入的内容长度不符合要求，请检查后重新输入"
            }

            // 系统错误
            backendMessage.contains("系统") || backendMessage.contains("内部") -> {
                "系统暂时不可用，请稍后重试"
            }

            // 其他业务错误
            backendMessage.contains("重复操作") -> {
                "操作过于频繁，请稍后再试"
            }

            // 如果是已经处理过的友好提示，直接返回
            backendMessage.contains("建议您") || backendMessage.contains("请尝试") -> {
                backendMessage
            }

            // 默认处理
            else -> backendMessage
        }
    }

    /**
     * 显示成功提示
     * @param context 上下文
     * @param message 成功消息
     */
    fun showSuccessMessage(context: Context, message: String = "注册成功") {
        UnifiedToast.showSuccess(context, message, ColorTheme.BLUE)
    }
}
