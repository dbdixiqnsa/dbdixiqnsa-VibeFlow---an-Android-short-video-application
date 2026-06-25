package com.tiktok.android_app.network

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.google.gson.Gson
import com.tiktok.android_app.LoginActivity
import com.tiktok.android_app.TikTokApplication
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.UnifiedToast
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 用户状态检测拦截器
 * 在每个HTTP请求后检测用户状态（是否被封禁）
 * 如果检测到用户被封禁（HTTP 403），显示封禁提示，清除Token并退出登录
 */
object UserStatusInterceptor {

    private const val TAG = "UserStatusInterceptor"
    private const val BAN_MESSAGE = "您的账户已被封禁，具体原因请联系客服"

    // 标记是否正在处理封禁（防止重复处理）
    @Volatile
    private var isHandlingBan = false

    /**
     * 创建用户状态检测拦截器
     */
    fun create(): Interceptor {
        return Interceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)

            // 检查是否是403封禁响应（但需要排除登录相关接口）
            if (response.code == 403 && !isExcludedPath(request.url.encodedPath)) {
                val responseBody = response.peekBody(1024 * 1024) // 最多读取1MB
                val bodyString = responseBody.string()

                try {
                    val apiResponse = Gson().fromJson(bodyString, ApiResponse::class.java)
                    // 检查是否是封禁消息
                    if (apiResponse?.message?.contains("封禁") == true || apiResponse?.code == 403) {
                        Log.w(TAG, "检测到用户被封禁，code=${apiResponse?.code}, message=${apiResponse?.message}")

                        // 在子线程中处理封禁逻辑
                        handleBanDetected()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "解析响应失败", e)
                }
            }

            response
        }
    }

    /**
     * 检查路径是否在排除列表中（登录相关接口不需要检测封禁）
     */
    private fun isExcludedPath(path: String): Boolean {
        val excludedPaths = listOf(
            "/users/sms-login",
            "/users/username-login",
            "/users/email-login",
            "/users/register",
            "/users/phone-register",
            "/users/username-register",
            "/users/send-sms-code",
            "/users/send-register-sms-code",
            "/users/send-reset-password-code",
            "/users/reset-password",
            "/users/bind-email",
            "/users/account-recovery"
        )
        return excludedPaths.any { path.contains(it) }
    }

    /**
     * 处理检测到封禁的情况
     * 由于拦截器运行在子线程，需要切换到主线程处理
     */
    private fun handleBanDetected() {
        // 防止重复处理
        if (isHandlingBan) {
            return
        }
        isHandlingBan = true

        val context = ApiClient.appContext
        if (context == null) {
            Log.e(TAG, "无法获取Application Context")
            isHandlingBan = false
            return
        }

        Handler(Looper.getMainLooper()).post {
            try {
                // 1. 显示深色透明居中提示，持续1.5秒
                val activity = TikTokApplication.currentActivity
                if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                    UnifiedToast.showCenter(activity, BAN_MESSAGE, ColorTheme.DARK_TRANSPARENT)
                } else {
                    // 兜底：使用系统Toast
                    Toast.makeText(context, BAN_MESSAGE, Toast.LENGTH_LONG).apply {
                        setGravity(android.view.Gravity.CENTER, 0, 0)
                        show()
                    }
                }

                // 2. 延迟1.5秒后执行退出登录
                Handler(Looper.getMainLooper()).postDelayed({
                    performLogout(context)
                }, 1500)

            } catch (e: Exception) {
                Log.e(TAG, "处理封禁逻辑失败", e)
                isHandlingBan = false
            }
        }
    }

    /**
     * 显示封禁提示Toast
     * 使用深色透明背景，居中显示
     */
    @Suppress("UNUSED")
    private fun showBanToast(context: Context) {
        // 已由handleBanDetected中的UnifiedToast替代
    }

    /**
     * 执行退出登录逻辑
     * 清除Token并重定向到登录页面
     */
    private fun performLogout(context: Context) {
        try {
            // 1. 清除用户缓存的Token和user_id
            val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .remove("user_token")
                .remove("user_id")
                .apply()
            Log.i(TAG, "已清除user_token和user_id")

            // 清除用户信息
            val userPrefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
            userPrefs.edit().clear().apply()
            Log.i(TAG, "已清除user_prefs")

            // 2. 发送强制登出广播
            val logoutIntent = Intent("com.tiktok.android_app.ACTION_FORCE_LOGOUT")
            logoutIntent.putExtra("reason", "user_banned")
            context.sendBroadcast(logoutIntent)
            Log.i(TAG, "已发送强制登出广播")

            // 3. 重定向到登录页面
            // 不使用 FLAG_ACTIVITY_NEW_TASK，保持在同一任务栈中
            // 不使用 FLAG_ACTIVITY_CLEAR_TOP，避免保留旧 Activity 状态
            val intent = Intent(context, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra("ban_reason", BAN_MESSAGE)
                putExtra("from_ban", true)
            }
            context.startActivity(intent)
            Log.i(TAG, "已重定向到登录页面")

        } catch (e: Exception) {
            Log.e(TAG, "执行退出登录失败", e)
        } finally {
            isHandlingBan = false
        }
    }

    /**
     * API响应结构（用于解析封禁响应）
     */
    private class ApiResponse {
        var code: Int = 0
        var message: String? = null
        var data: Any? = null
        var timestamp: Long = 0
    }
}
