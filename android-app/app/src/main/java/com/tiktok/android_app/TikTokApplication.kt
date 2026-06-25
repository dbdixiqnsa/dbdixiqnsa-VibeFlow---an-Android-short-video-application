package com.tiktok.android_app

import android.app.Activity
import android.app.Application
import android.util.Log
import com.tiktok.android_app.utils.GlobalLogFilter
import androidx.media3.common.util.Log as Media3Log
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tencent.map.geolocation.TencentLocationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import android.util.Log as AndroidLog

/**
 * TikTok应用Application类
 * 用于全局初始化和配置
 */
class TikTokApplication : Application() {

    companion object {
        private const val TAG = "TikTokApplication"
        // 创蓝闪验APP ID
        private const val APP_ID = "jjnjW9tN1Uh8nDnU"
        // application instance for global access
        @Volatile
        var instance: TikTokApplication? = null

        /**
         * 获取当前正在显示的Activity
         * 用于拦截器等非Activity上下文需要显示UI时使用
         */
        var currentActivity: Activity? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // 注册Activity生命周期回调，用于跟踪当前Activity
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {
                currentActivity = activity
            }
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {
                if (currentActivity === activity) {
                    currentActivity = null
                }
            }
        })

        // ============================================================
        // 设置支付宝沙箱环境（必须在任何支付调用之前设置）
        // 重要：沙箱联调必须设置！放在 Application.onCreate() 确保最早生效
        // ============================================================
        setupAlipaySandbox()

        // 初始化全局日志过滤器（现在会拦截所有System.out和System.err输出）
        GlobalLogFilter.initialize()

        // 设置ExoPlayer/Media3日志级别为OFF，彻底禁用所有日志
        Media3Log.setLogLevel(Media3Log.LOG_LEVEL_OFF)

        // 额外设置：通过反射强制禁用ExoPlayer的日志
        disableExoPlayerLogging()

        // 初始化 ApiClient (需要 app Context 用于拦截器)
        ApiClient.init(this)

        // 启动时检查 token 状态：若已过期则触发登出广播；若未过期则触发一次轻量请求以延长过期时间（后端会在响应头返回新的 token）
        checkAndRefreshTokenOnStartup()

        // 闪验 SDK 已移除，跳过初始化

        // 初始化腾讯地图定位 SDK（需要先同意隐私政策）
        try {
            // 设置用户同意隐私政策（v7.4.6+ 必须调用）
            TencentLocationManager.setUserAgreePrivacy(true)
            TencentLocationManager.getInstance(this)
            Log.i(TAG, "腾讯地图定位 SDK 初始化成功")
        } catch (e: Exception) {
            Log.w(TAG, "腾讯地图定位 SDK 初始化失败", e)
        }

        Log.i(TAG, "TikTok应用初始化完成，ExoPlayer日志已完全禁用")
    }

    /**
     * 设置支付宝沙箱环境
     * 重要：沙箱联调必须调用此方法！
     * 放在 Application.onCreate() 确保最早生效
     * 支付宝沙箱环境文档：https://opendocs.alipay.com/open/04zh1c
     */
    private fun setupAlipaySandbox() {
        Log.i(TAG, "🔧 开始设置支付宝沙箱环境...")

        // ============================================================
        // 方式1：使用反射调用 EnvUtils.setEnv(EnvEnum.SANDBOX)
        // 这是支付宝官方推荐的沙箱环境设置方式
        // ============================================================
        var sandboxSetSuccess = false
        try {
            val envUtilsClass = Class.forName("com.alipay.sdk.util.EnvUtils")
            val envEnumClass = Class.forName("com.alipay.sdk.util.EnvUtils\$EnvEnum")

            // 获取 SANDBOX 枚举值
            val sandboxEnum = envEnumClass.getEnumConstants()?.find {
                it.toString() == "SANDBOX"
            }

            if (sandboxEnum != null) {
                // 调用静态方法：EnvUtils.setEnv(EnvEnum.SANDBOX)
                val setEnvMethod = envUtilsClass.getMethod("setEnv", envEnumClass)
                setEnvMethod.invoke(null, sandboxEnum)
                Log.i(TAG, "✅ 已调用 EnvUtils.setEnv(EnvEnum.SANDBOX) 设置沙箱环境")
                sandboxSetSuccess = true
            } else {
                Log.w(TAG, "⚠️ 未找到 SANDBOX 枚举常量")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ EnvUtils.setEnv 失败: ${e.message}")
        }

        // ============================================================
        // 方式2：使用 AlipaySdk 直接设置（部分 SDK 版本支持）
        // ============================================================
        try {
            val alipaySdkClass = Class.forName("com.alipay.sdk.app.AlipaySdk")
            val setEnvField = alipaySdkClass.getDeclaredField("env")
            setEnvField.isAccessible = true
            val envEnumClass = Class.forName("com.alipay.sdk.util.EnvUtils\$EnvEnum")
            val sandboxEnum = envEnumClass.getEnumConstants()?.find {
                it.toString() == "SANDBOX"
            }
            if (sandboxEnum != null) {
                setEnvField.set(null, sandboxEnum)
                Log.i(TAG, "✅ 已直接设置 AlipaySdk.env = SANDBOX")
                sandboxSetSuccess = true
            }
        } catch (e: Exception) {
            // 这是备选方案，失败也无所谓
            Log.d(TAG, "ℹ️ 直接设置 env 字段失败（这是正常的）")
        }

        // ============================================================
        // 验证沙箱环境是否设置成功
        // ============================================================
        verifySandboxEnvironment()

        Log.i(TAG, "📋 沙箱环境设置完成 (success=$sandboxSetSuccess)")
    }

    /**
     * 验证沙箱环境是否设置成功
     */
    private fun verifySandboxEnvironment() {
        try {
            val alipaySdkClass = Class.forName("com.alipay.sdk.app.AlipaySdk")
            val envField = alipaySdkClass.getDeclaredField("env")
            envField.isAccessible = true
            val currentEnv = envField.get(null)
            Log.i(TAG, "🔍 当前 AlipaySdk.env = $currentEnv")

            if (currentEnv.toString() != "SANDBOX") {
                Log.w(TAG, "⚠️ 警告：沙箱环境可能未正确设置！当前环境: $currentEnv")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 无法验证沙箱环境: ${e.message}")
        }
    }

    private fun checkAndRefreshTokenOnStartup() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = this@TikTokApplication.getSharedPreferences("app_prefs", MODE_PRIVATE)
                val token = prefs.getString("user_token", "") ?: ""
                if (token.isNullOrBlank()) {
                    AndroidLog.d("TikTokApplication", "No stored user_token on startup")
                    return@launch
                }

                // 发起一个轻量的认证请求（获取用户 profile），后端认证通过会返回新的 X-Access-Token 以延长会话
                val api = ApiClient.createService(UserApiService::class.java)
                val response = withContext(Dispatchers.IO) { api.getUserProfile() }
                if (response.isSuccessful && response.body()?.code == 200) {
                    AndroidLog.d("TikTokApplication", "Token valid on startup, server refreshed token if applicable")
                    // token 已由拦截器自动更新到 SharedPreferences（如果后端返回 X-Access-Token）
                } else if (response.code() == 401) {
                    // 已过期或无效：清除本地 token 和 user_id 并通知应用登出
                    prefs.edit()
                        .remove("user_token")
                        .remove("user_id")
                        .apply()
                    AndroidLog.d("TikTokApplication", "Token expired on startup, cleared stored token/user_id and broadcasting logout")
                    val logoutIntent = Intent("com.tiktok.android_app.ACTION_FORCE_LOGOUT")
                    logoutIntent.putExtra("reason", "token_expired_on_startup")
                    this@TikTokApplication.sendBroadcast(logoutIntent)
                } else {
                    AndroidLog.w("TikTokApplication", "Token check on startup returned non-200/401: ${response.code()}")
                }
            } catch (e: Exception) {
                AndroidLog.w("TikTokApplication", "Failed to check/refresh token on startup: ${e.message}")
            }
        }
    }

    /**
     * 通过反射强制禁用ExoPlayer的日志输出
     */
    private fun disableExoPlayerLogging() {
        try {
            // 尝试通过系统属性禁用各种烦人的日志
            System.setProperty("log.tag.ExoPlayerImpl", "OFF")
            System.setProperty("log.tag.ExoPlayerImplInternal", "OFF")
            System.setProperty("log.tag.SimpleCache", "OFF")
            System.setProperty("log.tag.CacheDataSource", "OFF")
            System.setProperty("log.tag.TrafficStats", "OFF")
            System.setProperty("log.tag.Linux", "OFF")
            System.setProperty("log.tag.libc", "OFF")
            System.setProperty("log.tag.tok.android_app", "OFF")

            // 禁用系统属性访问警告
            System.setProperty("log.tag.vendor.display.enable_optimal_refresh_rate", "OFF")
            System.setProperty("log.tag.vendor_display_prop", "OFF")

            // 设置全局日志级别
            System.setProperty("log.level", "ERROR")

            // 尝试通过反射设置全局日志配置
            val logClass = Class.forName("androidx.media3.common.util.Log")
            val loggerField = logClass.getDeclaredField("logger")
            loggerField.isAccessible = true

            // 创建一个静默的logger
            val silentLogger = object {
                fun d(tag: String?, message: String?) {}
                fun i(tag: String?, message: String?) {}
                fun w(tag: String?, message: String?) {}
                fun e(tag: String?, message: String?) {}
                fun println(level: Int, tag: String?, message: String?) {}
            }

            loggerField.set(null, silentLogger)

        } catch (e: Exception) {
            // 静默忽略反射失败
        }
    }

    // No ShanYan initialization.
}
