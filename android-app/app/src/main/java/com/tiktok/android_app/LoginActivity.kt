package com.tiktok.android_app

import android.content.Context
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.net.Uri
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.SendSmsCodeRequest
import com.tiktok.android_app.network.SmsLoginRequest
import com.tiktok.android_app.network.UsernameLoginRequest
import com.tiktok.android_app.network.EmailLoginRequest
import com.tiktok.android_app.network.SendResetPasswordCodeRequest
import com.tiktok.android_app.network.ResetPasswordRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.model.ApiResponse
// ShanYan SDK removed from LoginActivity (manual input flow)

/**
 * 简单的登录页面实现（用于演示跳转）
 * 点击“一键登录”会写入 SharedPreferences 的 user_token 然后 finish 返回
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var btnLogin: Button
    private lateinit var loadingProgress: ProgressBar
    private lateinit var etPhoneInput: EditText
    private lateinit var etVerificationCode: EditText
    private lateinit var btnSendCode: TextView
    private lateinit var ivPasswordToggleLogin: ImageView
    private lateinit var userApiService: UserApiService

    // 倒计时相关的变量
    private var countdownHandler: Handler? = null
    private var countdownRunnable: Runnable? = null

    // 登录模式枚举
    enum class LoginMode {
        PHONE,      // 手机号验证码登录
        USERNAME,   // 用户名密码登录
        EMAIL       // 邮箱登录
    }

    private var currentLoginMode = LoginMode.PHONE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        // 初始化API客户端
        ApiClient.init(this)

        // 设置状态栏图标为深色（黑色）以配合白色背景的登录页面
        try {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = true
        } catch (e: Exception) {
            // 无需处理：兼容低版本或异常情况
        }

        // 检查Intent参数，确定默认登录模式
        val defaultMode = intent.getStringExtra("default_login_mode")
        currentLoginMode = when (defaultMode) {
            "phone" -> LoginMode.PHONE
            "username" -> LoginMode.USERNAME
            "email" -> LoginMode.EMAIL
            else -> LoginMode.PHONE // 默认手机号登录模式
        }

        etPhoneInput = findViewById<EditText>(R.id.etPhoneInput)
        etVerificationCode = findViewById<EditText>(R.id.etVerificationCode)
        btnSendCode = findViewById<TextView>(R.id.btnSendCode)
        btnLogin = findViewById<Button>(R.id.btnLogin)
        ivPasswordToggleLogin = findViewById<ImageView>(R.id.ivPasswordToggleLogin)

        // 初始化API服务
        userApiService = ApiClient.createService(UserApiService::class.java)
        val cbAgree = findViewById<CustomCheckBox>(R.id.cbAgree)
        val cbAgreeContainer = findViewById<FrameLayout>(R.id.cbAgreeContainer)
        val btnClose = findViewById<TextView>(R.id.btnCloseLogin)
        val tvHelp = findViewById<TextView>(R.id.tvHelp)
        val tvAgreeText = findViewById<TextView>(R.id.tvAgreeText)
        val tvRegisterText = findViewById<TextView>(R.id.tvRegisterText)
        loadingProgress = findViewById(R.id.loadingProgress)

        // 根据登录模式配置UI
        configureUIForLoginMode()

        // 重置验证码状态（每次进入页面都清理）
        resetVerificationCodeState()

        // 检查是否有正在进行的倒计时（已禁用，每次都重置）
        // checkAndRestoreCountdownState()

        // ShanYan SDK removed: show manual input by default

        // 打印诊断信息
        printDiagnostics()

        // 添加调试按钮
        addDebugButtons()

        // 初始化为手动输入状态（默认）
        resetLoginButton()

        // 设置获取验证码按钮监听器
        setupSendCodeButton()

        // 设置复选框容器的点击监听，扩大点击区域
        cbAgreeContainer.setOnClickListener {
            cbAgree.toggle()
        }

        // 绑定关闭与帮助按钮的行为
        btnClose.setOnClickListener {
            finish()
        }

        tvHelp.setOnClickListener {
            try {
                val intent = Intent(this, HelpActivity::class.java)
                startActivity(intent)
            } catch (e: Exception) {
                UnifiedToast.showErrorCenter(this, "无法打开帮助页面", ColorTheme.DARK_TRANSPARENT)
            }
        }

        // 其它登录方式点击事件
        val tvLoginOtherAccount = findViewById<TextView>(R.id.tvLoginOtherAccount)
        tvLoginOtherAccount.setOnClickListener {
            val intent = Intent(this, LoginMethodsActivity::class.java).apply {
                putExtra("current_mode", currentLoginMode.name)
            }
            startActivityForResult(intent, 1001) // 请求码 1001 用于区分结果
        }

        // 密码可见性切换
        ivPasswordToggleLogin.setOnClickListener {
            togglePasswordVisibility(etVerificationCode, ivPasswordToggleLogin)
        }


        // 使主页面的协议文本中的“用户协议”和“隐私政策”可点击且为蓝色
        try {
            val agreeFull = tvAgreeText.text.toString()
            val spannable = SpannableString(agreeFull)
            val p1 = agreeFull.indexOf("用户协议")
            val p2 = agreeFull.indexOf("隐私政策")
            val linkColor = ForegroundColorSpan(resources.getColor(R.color.follow_blue))
            if (p1 >= 0) {
                spannable.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        val intent = Intent(this@LoginActivity, PolicyActivity::class.java)
                        intent.putExtra("title", "用户协议")
                        intent.putExtra("content", "用户协议的一切解释权归Lgy所有")
                        startActivity(intent)
                    }
                }, p1, p1 + "用户协议".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(linkColor, p1, p1 + "用户协议".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (p2 >= 0) {
                spannable.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        val intent = Intent(this@LoginActivity, PolicyActivity::class.java)
                        intent.putExtra("title", "隐私政策")
                        intent.putExtra("content", "隐私政策的一切解释权归Lgy所有")
                        startActivity(intent)
                    }
                }, p2, p2 + "隐私政策".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(linkColor, p2, p2 + "隐私政策".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            tvAgreeText.text = spannable
            tvAgreeText.movementMethod = LinkMovementMethod.getInstance()
            tvAgreeText.highlightColor = Color.TRANSPARENT
        } catch (_: Exception) {}

        // 处理注册文本的点击事件
        try {
            val registerFull = tvRegisterText.text.toString()
            val spannable = SpannableString(registerFull)
            val registerStart = registerFull.indexOf("前往注册")
            if (registerStart >= 0) {
                val registerEnd = registerStart + "前往注册".length
                val linkColor = ForegroundColorSpan(resources.getColor(R.color.follow_blue))
                spannable.setSpan(linkColor, registerStart, registerEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        val intent = Intent(this@LoginActivity, RegisterActivity::class.java)
                        startActivity(intent)
                    }
                }, registerStart, registerEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            tvRegisterText.text = spannable
            tvRegisterText.movementMethod = LinkMovementMethod.getInstance()
            tvRegisterText.highlightColor = Color.TRANSPARENT
        } catch (_: Exception) {}

        // 注意：按钮的点击行为由 resetLoginButton() 设置。
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            val loginModeParam = data.getStringExtra("login_mode")
            val newMode = when (loginModeParam) {
                "username" -> LoginMode.USERNAME
                "email" -> LoginMode.EMAIL
                else -> LoginMode.PHONE
            }

            // 更新登录模式并重新配置UI
            if (newMode != currentLoginMode) {
                currentLoginMode = newMode

                // 全面清理和重置状态
                clearAllInputFields()
                configureUIForLoginMode()
                resetAllStates()
            }
        }
    }

    /**
     * 清空所有输入框
     */
    private fun clearAllInputFields() {
        etPhoneInput.text.clear()
        etVerificationCode.text.clear()
    }

    /**
     * 重置所有相关状态
     */
    private fun resetAllStates() {
        // 重置验证码相关状态
        resetVerificationCodeState()
        resetSendCodeButton()

        // 重置登录按钮状态
        loadingProgress.visibility = View.GONE
        btnLogin.isEnabled = true
        btnLogin.text = "登录"

        // 重置协议复选框状态（如果需要的话）
        // findViewById<CustomCheckBox>(R.id.cbAgree).isChecked = false
    }




    /**
     * 开始一键登录流程
     * 使用闪验API获取手机号并登录
     */
    // Removed OneClickLogin flow; replaced with manual input flow.

    /**
     * 添加调试按钮 (仅用于开发调试)
     */
    private fun addDebugButtons() {
        try {
            // 动态创建调试按钮
            val debugButton = Button(this).apply {
                id = View.generateViewId() // 使用动态生成的ID
                text = "🔧 调试信息"
                textSize = 12f
                setBackgroundColor(android.graphics.Color.parseColor("#FF9800"))
                setTextColor(android.graphics.Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    80
                ).apply {
                    setMargins(16, 8, 16, 8)
                }

                setOnClickListener {
                    android.util.Log.d("ShanYanDebug", "=== 用户点击调试按钮 ===")
                    printDiagnostics()
                }
            }

            // 将调试按钮添加到布局中
            val rootLayout = findViewById<LinearLayout>(android.R.id.content)
            if (rootLayout != null && rootLayout.childCount > 0) {
                val mainLayout = rootLayout.getChildAt(0) as? LinearLayout
                mainLayout?.addView(debugButton, mainLayout.childCount - 1)
            }
        } catch (e: Exception) {
            android.util.Log.w("LoginActivity", "Failed to add debug button: ${e.message}")
        }
    }

    /**
     * 测试SDK初始化
     */
    // SDK initialization test removed.

    /**
     * 打印诊断信息
     */
    private fun printDiagnostics() {
        try {
            android.util.Log.d("ShanYanDebug", "=== 调试信息 ===")
            android.util.Log.d("ShanYanDebug", "Package name: ${packageName}")
            android.util.Log.d("ShanYanDebug", "Android version: ${android.os.Build.VERSION.RELEASE}")
            android.util.Log.d("ShanYanDebug", "Device: ${android.os.Build.MODEL}")
            android.util.Log.d("ShanYanDebug", "SDK version: ${android.os.Build.VERSION.SDK_INT}")

            val hasPhoneState = android.content.pm.PackageManager.PERMISSION_GRANTED ==
                checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE)
            android.util.Log.d("ShanYanDebug", "READ_PHONE_STATE permission: $hasPhoneState")

            val hasNetworkState = android.content.pm.PackageManager.PERMISSION_GRANTED ==
                checkSelfPermission(android.Manifest.permission.ACCESS_NETWORK_STATE)
            android.util.Log.d("ShanYanDebug", "ACCESS_NETWORK_STATE permission: $hasNetworkState")

            android.util.Log.d("ShanYanDebug", "=== 调试信息结束 ===")
        } catch (e: Exception) {
            android.util.Log.e("ShanYanDiagnostics", "获取诊断信息失败", e)
        }
    }

    /**
     * 开始登录流程，显示加载动画后跳转到首页
     */
    private fun startLoginProcess(displayName: String = "") {
        // 禁用按钮避免重复点击
        btnLogin.isEnabled = false

        // 隐藏按钮文字并显示加载进度条
        val originalText = btnLogin.text.toString()
        btnLogin.text = ""
        loadingProgress.visibility = View.VISIBLE

        // 0.5 秒后结束动画并跳转
        Handler(Looper.getMainLooper()).postDelayed({
            // 隐藏加载进度条，恢复按钮文本
            loadingProgress.visibility = View.GONE
            btnLogin.text = originalText
            btnLogin.isEnabled = true

            // 保存登录状态
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            prefs.edit().putString("user_token", "dummy_token").apply()

            // 跳转到首页，并携带显示名用于在首页显示登录成功提示
            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            if (displayName.isNotEmpty()) {
                intent.putExtra("login_success_display_name", displayName)
            }
            startActivity(intent)

            // 关闭当前页面
            finish()
        }, 500)
    }

    /**
     * 执行最终登录
     */
    private fun performFinalLogin(mobileNumber: String) {
        // 显示加载动画
        btnLogin.isEnabled = false
        val originalText = btnLogin.text.toString()
        btnLogin.text = ""
        loadingProgress.visibility = View.VISIBLE

        // 延迟500ms模拟登录过程
        Handler(Looper.getMainLooper()).postDelayed({
            // 隐藏加载进度条，恢复按钮文本
            loadingProgress.visibility = View.GONE
            btnLogin.text = originalText
            btnLogin.isEnabled = true


            // 保存登录状态
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            prefs.edit().putString("user_token", "shanyan_login_token_${System.currentTimeMillis()}").apply()

            // 跳转到首页，优先使用保存的用户名，否则使用手机号
            val intent = Intent(this@LoginActivity, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            val savedUsername = prefs.getString("username", null)
            val displayName = savedUsername ?: mobileNumber
            intent.putExtra("login_success_display_name", displayName)
            startActivity(intent)
            finish()
        }, 500)
    }

    /**
     * 重置登录按钮状态
     */
    private fun performManualLogin() {
        val phone = etPhoneInput.text.toString().trim()
        val verificationCode = etVerificationCode.text.toString().trim()

        android.util.Log.d("LoginActivity", "performManualLogin called - phone: $phone, code: $verificationCode")
        android.util.Log.d("LoginActivity", "etPhoneInput.text: '${etPhoneInput.text}'")
        android.util.Log.d("LoginActivity", "etVerificationCode.text: '${etVerificationCode.text}'")

        if (!phone.matches(Regex("^1\\d{10}$"))) {
            UnifiedToast.showErrorCenter(this, "请输入有效的11位手机号", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (verificationCode.length != 4 || !verificationCode.matches(Regex("\\d{4}"))) {
            UnifiedToast.showErrorCenter(this, "请输入4位数字验证码", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 验证验证码（模拟）
        if (validateVerificationCode(phone, verificationCode)) {
            android.util.Log.d("LoginActivity", "Verification successful, proceeding with login")
            performSmsLogin(phone, verificationCode)
        } else {
            android.util.Log.d("LoginActivity", "Verification failed")
            UnifiedToast.showErrorCenter(this, "验证码错误或已过期", ColorTheme.DARK_TRANSPARENT)
        }
    }

    /**
     * 验证验证码（模拟）
     */
    private fun validateVerificationCode(phone: String, code: String): Boolean {
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val storedCode = prefs.getString("verification_code", "")
        val storedTime = prefs.getLong("verification_time", 0)

        android.util.Log.d("LoginActivity", "Validating code - Input: phone='$phone', code='$code'")
        android.util.Log.d("LoginActivity", "Stored data - code='$storedCode', time=$storedTime")

        // 检查验证码是否存在
        if (storedCode.isNullOrEmpty() || storedTime == 0L) {
            android.util.Log.d("LoginActivity", "No stored verification code found")
            return false
        }

        // 检查验证码是否过期（60秒内有效）
        val currentTime = System.currentTimeMillis()
        val timeDiff = currentTime - storedTime
        android.util.Log.d("LoginActivity", "Time difference: ${timeDiff}ms, max allowed: ${60 * 1000}ms")

        if (timeDiff > 60 * 1000) {
            android.util.Log.d("LoginActivity", "Code expired")
            return false
        }

        // 只验证验证码是否匹配，不验证手机号
        val codeMatch = storedCode == code
        android.util.Log.d("LoginActivity", "Validation result - code match: $codeMatch")

        return codeMatch
    }

    /**
     * 执行短信登录
     */
    private fun performSmsLogin(phone: String, verificationCode: String) {
        // 显示加载动画
        btnLogin.isEnabled = false
        val originalText = btnLogin.text.toString()
        btnLogin.text = ""
        loadingProgress.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = SmsLoginRequest(phone = phone, verificationCode = verificationCode)
                val response = userApiService.smsLogin(request)

                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    loadingProgress.visibility = View.GONE
                    btnLogin.text = originalText
                    btnLogin.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val loginData = response.body()?.data
                        if (loginData != null) {
                            // 检查用户状态
                            if (loginData.status == 0) {
                                // 用户已被封禁，显示提示并阻止登录
                                loadingProgress.visibility = View.GONE
                                btnLogin.text = originalText
                                btnLogin.isEnabled = true
                                UnifiedToast.showCenter(this@LoginActivity, "该账号已被封禁", ColorTheme.DARK_TRANSPARENT)
                                return@withContext
                            }

                            android.util.Log.d("LoginActivity", "SMS Login successful - token: ${loginData.token.take(20)}..., userId: ${loginData.userId}, username: ${loginData.username}, status: ${loginData.status}")

                            // 清空之前的用户信息缓存
                            clearUserInfoCache()

                            // 保存登录状态
                            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                            prefs.edit()
                                .putString("user_token", loginData.token)
                                .putString("user_id", loginData.userId.toString())
                                .putString("username", loginData.username)
                                .apply()

                            // 同时保存到 user_prefs 供 TiktokAdapter 检查登录状态使用
                            val userPrefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                            userPrefs.edit()
                                .putLong("user_id", loginData.userId)
                                .putString("username", loginData.username)
                                .apply()

                            android.util.Log.d("LoginActivity", "Token saved to prefs: ${loginData.token.take(20)}...")

                            // 跳转到首页
                            val intent = Intent(this@LoginActivity, MainActivity::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            intent.putExtra("login_success_display_name", loginData.nickname ?: loginData.username)
                            startActivity(intent)
                            finish()
                        } else {
                            UnifiedToast.showErrorCenter(this@LoginActivity, "登录失败：响应数据为空", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        // 处理HTTP错误状态码或API错误
                        val errorMsg = when (response.code()) {
                            401 -> {
                                // 从错误响应体解析真实错误信息
                                try {
                                    val errorBodyStr = response.errorBody()?.string()
                                    if (!errorBodyStr.isNullOrEmpty()) {
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBodyStr, ApiResponse::class.java)
                                        errorResponse?.message ?: "账号或密码错误"
                                    } else {
                                        response.body()?.message ?: "账号或密码错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "账号或密码错误"
                                }
                            }
                            400 -> {
                                // 尝试从错误响应体解析验证错误信息
                                try {
                                    val errorBody = response.errorBody()?.string()
                                    if (errorBody != null) {
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBody, com.tiktok.android_app.network.ApiResponse::class.java)
                                        errorResponse?.message ?: "请求参数错误"
                                    } else {
                                        response.body()?.message ?: "请求参数错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "请求参数错误"
                                }
                            }
                            500 -> "服务器内部错误"
                            else -> response.body()?.message ?: "登录失败"
                        }
                        UnifiedToast.showErrorCenter(this@LoginActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    loadingProgress.visibility = View.GONE
                    btnLogin.text = originalText
                    btnLogin.isEnabled = true

                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun resetLoginButton() {
        btnLogin.text = "登录"
        btnLogin.setOnClickListener {
            if (!findViewById<CustomCheckBox>(R.id.cbAgree).isChecked) {
                showAgreementDialog()
            } else {
                when (currentLoginMode) {
                    LoginMode.PHONE -> performManualLogin()
                    LoginMode.USERNAME -> performUsernameLogin()
                    LoginMode.EMAIL -> performEmailLogin()
                }
            }
        }
        loadingProgress.visibility = View.GONE
        btnLogin.isEnabled = true
        etPhoneInput.setText("")
        etPhoneInput.hint = "请输入手机号"
        etVerificationCode.setText("")
        resetSendCodeButton()
    }

    /**
     * 设置获取验证码按钮
     */
    private fun setupSendCodeButton() {
        btnSendCode.setOnClickListener {
            val phone = etPhoneInput.text.toString().trim()
            if (!phone.matches(Regex("^1\\d{10}$"))) {
                UnifiedToast.showErrorCenter(this, "请输入有效的11位手机号", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 显示滑动验证弹窗
            val slideDialog = SlideVerificationDialog(this) { verificationCode ->
                // 验证完成后发送验证码
                android.util.Log.d("LoginActivity", "Slide verification callback called with code: $verificationCode")
                sendVerificationCodeAfterSlide(phone, verificationCode)
            }
            slideDialog.showWithAnimation()
        }
    }

    /**
     * 发送验证码（前端生成模拟验证码）
     */
    private fun sendVerificationCodeAfterSlide(phone: String, verificationCode: String) {
        android.util.Log.d("LoginActivity", "sendVerificationCodeAfterSlide called with phone: $phone, code: $verificationCode")

        // 清除之前的验证码状态，确保状态一致
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .remove("verification_time")
            .remove("verification_code")
            .apply()

        // 直接生成模拟验证码，不发送网络请求
        val simulatedCode = generateSimulatedVerificationCode()
        android.util.Log.d("LoginActivity", "Generated simulated verification code: $simulatedCode")

        // 显示成功提示
        UnifiedToast.showSuccessCenter(this@LoginActivity, "验证码发送成功", ColorTheme.DARK_TRANSPARENT)

        // 保存验证码信息（不保存手机号）
        prefs.edit()
            .putLong("verification_time", System.currentTimeMillis())
            .putString("verification_code", simulatedCode)
            .apply()

        // 显示验证码
        android.util.Log.d("LoginActivity", "Calling showVerificationCode with: $simulatedCode")
        showVerificationCode(simulatedCode)

        // 开始倒计时
        android.util.Log.d("LoginActivity", "Calling startCountdown")
        startCountdown()
    }

    private fun sendVerificationCode(phone: String) {
        // 这个方法现在被sendVerificationCodeAfterSlide替代
        sendVerificationCodeAfterSlide(phone, "")
    }

    /**
     * 清空用户信息缓存（切换账号时调用）
     */
    private fun clearUserInfoCache() {
        try {
            // 清空MainActivity中的用户资料缓存
            val userPrefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
            userPrefs.edit().clear().apply()

            // 清空其他可能的缓存
            val appPrefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            // 只清除用户信息相关，不清除token
            appPrefs.edit()
                .remove("user_id")
                .remove("username")
                .apply()

            android.util.Log.d("LoginActivity", "User info cache cleared for account switch")
        } catch (e: Exception) {
            android.util.Log.w("LoginActivity", "Failed to clear user info cache: ${e.message}")
        }
    }

    /**
     * 重置验证码状态
     */
    private fun resetVerificationCodeState() {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        prefs.edit()
            .remove("verification_time")
            .remove("verification_code")
            .apply()

        // 隐藏验证码显示区域
        val tvCodeDisplay = findViewById<TextView>(R.id.tvVerificationCodeDisplay)
        tvCodeDisplay?.visibility = View.GONE

        // 重置发送验证码按钮（强制重置状态）
        btnSendCode.isEnabled = true
        btnSendCode.text = "获取验证码"
        btnSendCode.setTextColor(resources.getColor(R.color.follow_blue))
    }

    /**
     * 检查并恢复倒计时状态
     */
    private fun checkAndRestoreCountdownState() {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val storedTime = prefs.getLong("verification_time", 0)
        val storedCode = prefs.getString("verification_code", null)

        if (storedTime > 0 && storedCode != null) {
            val currentTime = System.currentTimeMillis()
            val elapsedTime = (currentTime - storedTime) / 1000 // 转换为秒

            if (elapsedTime < 60) {
                // 还有剩余倒计时时间
                val remainingTime = 60 - elapsedTime.toInt()
                startCountdownWithRemainingTime(remainingTime)

                // 显示验证码
                showVerificationCode(storedCode)
            } else {
                // 倒计时已过期，清理数据并隐藏验证码显示区域
                prefs.edit()
                    .remove("verification_time")
                    .remove("verification_code")
                    .apply()

                // 隐藏验证码显示区域
                val tvCodeDisplay = findViewById<TextView>(R.id.tvVerificationCodeDisplay)
                tvCodeDisplay?.visibility = View.GONE
            }
        }
    }

    /**
     * 从指定剩余时间开始倒计时
     */
    private fun startCountdownWithRemainingTime(remainingSeconds: Int) {
        // 先停止之前的倒计时
        stopCountdown()

        btnSendCode.isEnabled = false
        var countdown = remainingSeconds

        countdownHandler = Handler(Looper.getMainLooper())
        countdownRunnable = object : Runnable {
            override fun run() {
                if (countdown > 0) {
                    btnSendCode.text = "${countdown}s"
                    btnSendCode.setTextColor(resources.getColor(android.R.color.darker_gray))
                    countdown--
                    countdownHandler?.postDelayed(this, 1000)
                } else {
                    resetSendCodeButton()
                }
            }
        }
        countdownHandler?.post(countdownRunnable!!)
    }

    /**
     * 生成模拟验证码
     */
    private fun generateSimulatedVerificationCode(): String {
        return kotlin.random.Random.nextInt(1000, 9999).toString()
    }

    /**
     * 显示验证码
     */
    private fun showVerificationCode(code: String) {
        // 显示验证码在验证码输入框旁边
        android.util.Log.d("LoginActivity", "showVerificationCode called with: $code")
        val tvCodeDisplay = findViewById<TextView>(R.id.tvVerificationCodeDisplay)
        android.util.Log.d("LoginActivity", "tvCodeDisplay found: ${tvCodeDisplay != null}")
        tvCodeDisplay?.apply {
            text = "验证码: $code"
            visibility = View.VISIBLE
            android.util.Log.d("LoginActivity", "Verification code displayed: 验证码: $code")
        }
    }

    /**
     * 开始倒计时
     */
    private fun startCountdown() {
        android.util.Log.d("LoginActivity", "startCountdown called")
        btnSendCode.isEnabled = false
        android.util.Log.d("LoginActivity", "Button disabled")
        var countdown = 60

        // 先停止之前的倒计时
        stopCountdown()

        countdownHandler = Handler(Looper.getMainLooper())
        countdownRunnable = object : Runnable {
            override fun run() {
                if (countdown > 0) {
                    btnSendCode.text = "${countdown}s"
                    btnSendCode.setTextColor(resources.getColor(android.R.color.darker_gray))
                    countdown--
                    countdownHandler?.postDelayed(this, 1000)
                } else {
                    resetSendCodeButton()
                }
            }
        }
        countdownHandler?.post(countdownRunnable!!)
    }

    /**
     * 停止倒计时
     */
    private fun stopCountdown() {
        countdownRunnable?.let { runnable ->
            countdownHandler?.removeCallbacks(runnable)
        }
        countdownHandler = null
        countdownRunnable = null
    }

    /**
     * 重置获取验证码按钮
     */
    private fun resetSendCodeButton() {
        // 先停止任何正在进行的倒计时
        stopCountdown()

        btnSendCode.isEnabled = true
        btnSendCode.text = "获取验证码"
        btnSendCode.setTextColor(resources.getColor(R.color.follow_blue))

        // 隐藏验证码显示区域
        val tvCodeDisplay = findViewById<TextView>(R.id.tvVerificationCodeDisplay)
        tvCodeDisplay?.visibility = View.GONE
    }

    /**
     * 显示协议同意对话框
     */
    private fun showAgreementDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_login_agreement, null)
        val tvSubtitle = dialogView.findViewById<TextView>(R.id.tvDialogSubtitle)
        val btnAgree = dialogView.findViewById<Button>(R.id.btnDialogAgree)
        val tvDisagree = dialogView.findViewById<TextView>(R.id.tvDialogDisagree)

        val full = "已阅读并同意 用户协议 和 隐私政策"
        val spannable = SpannableString(full)
        val p1 = full.indexOf("用户协议")
        val p2 = full.indexOf("隐私政策")
        val linkColor = ForegroundColorSpan(resources.getColor(R.color.follow_blue))
        if (p1 >= 0) {
            spannable.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) {
                    val intent = Intent(this@LoginActivity, PolicyActivity::class.java)
                    intent.putExtra("title", "用户协议")
                    intent.putExtra("content", "用户协议的一切解释权归Lgy所有")
                    startActivity(intent)
                }
            }, p1, p1 + "用户协议".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            spannable.setSpan(linkColor, p1, p1 + "用户协议".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (p2 >= 0) {
            spannable.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) {
                    val intent = Intent(this@LoginActivity, PolicyActivity::class.java)
                    intent.putExtra("title", "隐私政策")
                    intent.putExtra("content", "隐私政策的一切解释权归Lgy所有")
                    startActivity(intent)
                }
            }, p2, p2 + "隐私政策".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            spannable.setSpan(linkColor, p2, p2 + "隐私政策".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        tvSubtitle.text = spannable
        tvSubtitle.movementMethod = LinkMovementMethod.getInstance()
        tvSubtitle.highlightColor = Color.TRANSPARENT

        val alertDialog = androidx.appcompat.app.AlertDialog.Builder(this).create()
        alertDialog.setView(dialogView)
        alertDialog.show()
        // make rounded background show correctly and enforce width to match design
        alertDialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        try {
            val widthPx = (resources.displayMetrics.density * 320).toInt()
            alertDialog.window?.setLayout(widthPx, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        } catch (_: Exception) {}

        btnAgree.setOnClickListener {
            findViewById<CustomCheckBox>(R.id.cbAgree).isChecked = true
            alertDialog.dismiss()

            // 协议同意后，根据登录模式调用相应的验证方法
            when (currentLoginMode) {
                LoginMode.PHONE -> performManualLogin()
                LoginMode.USERNAME -> performUsernameLogin()
                LoginMode.EMAIL -> performEmailLogin()
            }
        }

        tvDisagree.setOnClickListener {
            alertDialog.dismiss()
        }
    }

    /**
     * 显示登录方式选择对话框
     */

    /**
     * 显示用户名密码登录对话框
     */

    /**
     * 显示邮箱登录对话框
     */

    /**
     * 执行用户名密码登录
     */
    private fun performUsernamePasswordLogin(
        username: String,
        password: String,
        loginButton: Button,
        progressBar: ProgressBar,
        dialog: androidx.appcompat.app.AlertDialog
    ) {
        // 显示加载动画
        loginButton.isEnabled = false
        val originalText = loginButton.text.toString()
        loginButton.text = ""
        progressBar.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = com.tiktok.android_app.network.UsernameLoginRequest(username = username, password = password)
                val response = userApiService.usernameLogin(request)

                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    progressBar.visibility = View.GONE
                    loginButton.text = originalText
                    loginButton.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val loginData = response.body()?.data
                        if (loginData != null) {
                            // 检查用户状态
                            if (loginData.status == 0) {
                                // 用户已被封禁，显示提示并阻止登录
                                UnifiedToast.showCenter(this@LoginActivity, "该账号已被封禁", ColorTheme.DARK_TRANSPARENT)
                                return@withContext
                            }

                            // 清空之前的用户信息缓存
                            clearUserInfoCache()

                            // 保存登录状态
                            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                            prefs.edit()
                                .putString("user_token", loginData.token)
                                .putString("user_id", loginData.userId.toString())
                                .putString("username", loginData.username)
                                .apply()

                            // 同时保存到 user_prefs 供 TiktokAdapter 检查登录状态使用
                            val userPrefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                            userPrefs.edit()
                                .putLong("user_id", loginData.userId)
                                .putString("username", loginData.username)
                                .apply()

                            // 关闭对话框并跳转到首页
                            dialog.dismiss()
                            val intent = Intent(this@LoginActivity, MainActivity::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            startActivity(intent)
                            finish()
                        } else {
                            UnifiedToast.showErrorCenter(this@LoginActivity, "登录失败：响应数据为空", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        // 处理HTTP错误状态码或API错误
                        val errorMsg = when (response.code()) {
                            401 -> {
                                // 从错误响应体解析真实错误信息
                                try {
                                    val errorBodyStr = response.errorBody()?.string()
                                    if (!errorBodyStr.isNullOrEmpty()) {
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBodyStr, ApiResponse::class.java)
                                        errorResponse?.message ?: "账号或密码错误"
                                    } else {
                                        response.body()?.message ?: "账号或密码错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "账号或密码错误"
                                }
                            }
                            400 -> {
                                // 尝试从错误响应体解析验证错误信息
                                try {
                                    val errorBody = response.errorBody()?.string()
                                    if (errorBody != null) {
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBody, com.tiktok.android_app.network.ApiResponse::class.java)
                                        errorResponse?.message ?: "请求参数错误"
                                    } else {
                                        response.body()?.message ?: "请求参数错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "请求参数错误"
                                }
                            }
                            500 -> "服务器内部错误"
                            else -> response.body()?.message ?: "登录失败"
                        }
                        UnifiedToast.showErrorCenter(this@LoginActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    progressBar.visibility = View.GONE
                    loginButton.text = originalText
                    loginButton.isEnabled = true

                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 执行邮箱登录
     */
    private fun performEmailLogin(
        email: String,
        password: String,
        loginButton: Button,
        progressBar: ProgressBar,
        dialog: androidx.appcompat.app.AlertDialog
    ) {
        // 显示加载动画
        loginButton.isEnabled = false
        val originalText = loginButton.text.toString()
        loginButton.text = ""
        progressBar.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = com.tiktok.android_app.network.EmailLoginRequest(email = email, password = password)
                val response = userApiService.emailLogin(request)

                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    progressBar.visibility = View.GONE
                    loginButton.text = originalText
                    loginButton.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val loginData = response.body()?.data
                        if (loginData != null) {
                            // 检查用户状态
                            if (loginData.status == 0) {
                                // 用户已被封禁，显示提示并阻止登录
                                UnifiedToast.showCenter(this@LoginActivity, "该账号已被封禁", ColorTheme.DARK_TRANSPARENT)
                                return@withContext
                            }

                            // 清空之前的用户信息缓存
                            clearUserInfoCache()

                            // 保存登录状态
                            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                            prefs.edit()
                                .putString("user_token", loginData.token)
                                .putString("user_id", loginData.userId.toString())
                                .putString("username", loginData.username)
                                .apply()

                            // 同时保存到 user_prefs 供 TiktokAdapter 检查登录状态使用
                            val userPrefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                            userPrefs.edit()
                                .putLong("user_id", loginData.userId)
                                .putString("username", loginData.username)
                                .apply()

                            // 关闭对话框并跳转到首页
                            dialog.dismiss()
                            val intent = Intent(this@LoginActivity, MainActivity::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            startActivity(intent)
                            finish()
                        } else {
                            UnifiedToast.showErrorCenter(this@LoginActivity, "登录失败：响应数据为空", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        // 处理HTTP错误状态码或API错误
                        val errorMsg = when (response.code()) {
                            401 -> {
                                // 从错误响应体解析真实错误信息
                                try {
                                    val errorBodyStr = response.errorBody()?.string()
                                    if (!errorBodyStr.isNullOrEmpty()) {
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBodyStr, ApiResponse::class.java)
                                        errorResponse?.message ?: "账号或密码错误"
                                    } else {
                                        response.body()?.message ?: "账号或密码错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "账号或密码错误"
                                }
                            }
                            400 -> {
                                // 尝试从错误响应体解析验证错误信息
                                try {
                                    val errorBody = response.errorBody()?.string()
                                    if (errorBody != null) {
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBody, com.tiktok.android_app.network.ApiResponse::class.java)
                                        errorResponse?.message ?: "请求参数错误"
                                    } else {
                                        response.body()?.message ?: "请求参数错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "请求参数错误"
                                }
                            }
                            500 -> "服务器内部错误"
                            else -> response.body()?.message ?: "登录失败"
                        }
                        UnifiedToast.showErrorCenter(this@LoginActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    progressBar.visibility = View.GONE
                    loginButton.text = originalText
                    loginButton.isEnabled = true

                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 显示忘记密码对话框
     */

    /**
     * 显示登录方式选择对话框
     */

    /**
     * 显示邮箱重置密码对话框
     */

    /**
     * 显示手机号重置密码对话框
     */

    /**
     * 发送邮箱重置密码验证码
     */
    private fun sendResetPasswordCode(email: String, sendButton: TextView) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = com.tiktok.android_app.network.SendResetPasswordCodeRequest(email = email)
                val response = userApiService.sendResetPasswordCode(request)

                withContext(Dispatchers.Main) {
                    android.util.Log.d("LoginActivity", "API response received: isSuccessful=${response.isSuccessful}, code=${response.body()?.code}")
                    if (response.isSuccessful && response.body()?.code == 200) {
                        val responseData = response.body()?.data
                        if (responseData?.success == true) {
                            android.util.Log.d("LoginActivity", "API call successful, about to show code and start countdown")
                            UnifiedToast.showSuccessCenter(this@LoginActivity, "验证码发送成功", ColorTheme.DARK_TRANSPARENT)
                            startResetCountdown(sendButton)
                        } else {
                            UnifiedToast.showCenter(this@LoginActivity, responseData?.message ?: "发送失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        UnifiedToast.showErrorCenter(this@LoginActivity, "网络请求失败", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 发送手机号重置密码验证码
     */
    private fun sendPhoneResetCode(phone: String, sendButton: TextView) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = SendSmsCodeRequest(phone = phone)
                val response = userApiService.sendSmsCode(request)

                withContext(Dispatchers.Main) {
                    android.util.Log.d("LoginActivity", "API response received: isSuccessful=${response.isSuccessful}, code=${response.body()?.code}")
                    if (response.isSuccessful && response.body()?.code == 200) {
                        val responseData = response.body()?.data
                        if (responseData?.success == true) {
                            android.util.Log.d("LoginActivity", "API call successful, about to show code and start countdown")
                            UnifiedToast.showSuccessCenter(this@LoginActivity, "验证码发送成功", ColorTheme.DARK_TRANSPARENT)
                            startResetCountdown(sendButton)
                        } else {
                            UnifiedToast.showCenter(this@LoginActivity, responseData?.message ?: "发送失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        UnifiedToast.showErrorCenter(this@LoginActivity, "网络请求失败", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 开始重置密码倒计时
     */
    private fun startResetCountdown(sendButton: TextView) {
        sendButton.isEnabled = false
        var countdown = 60

        val handler = Handler(Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                if (countdown > 0) {
                    sendButton.text = "${countdown}s"
                    sendButton.setTextColor(resources.getColor(android.R.color.darker_gray))
                    countdown--
                    handler.postDelayed(this, 1000)
                } else {
                    sendButton.isEnabled = true
                    sendButton.text = "获取验证码"
                    sendButton.setTextColor(resources.getColor(R.color.follow_blue))
                }
            }
        }
        handler.post(runnable)
    }

    /**
     * 执行邮箱密码重置
     */
    private fun performPasswordReset(
        email: String,
        code: String,
        newPassword: String,
        resetButton: Button,
        progressBar: ProgressBar,
        dialog: androidx.appcompat.app.AlertDialog
    ) {
        resetButton.isEnabled = false
        val originalText = resetButton.text.toString()
        resetButton.text = ""
        progressBar.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = com.tiktok.android_app.network.ResetPasswordRequest(
                    email = email,
                    verificationCode = code,
                    newPassword = newPassword
                )
                val response = userApiService.resetPassword(request)

                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    resetButton.text = originalText
                    resetButton.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val responseData = response.body()?.data
                        if (responseData?.success == true) {
                            UnifiedToast.showSuccessCenter(this@LoginActivity, "密码重置成功", ColorTheme.DARK_TRANSPARENT)
                            dialog.dismiss()
                        } else {
                            UnifiedToast.showCenter(this@LoginActivity, responseData?.message ?: "重置失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        val errorMsg = response.body()?.message ?: "重置失败"
                        UnifiedToast.showErrorCenter(this@LoginActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    resetButton.text = originalText
                    resetButton.isEnabled = true

                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 执行手机号密码重置
     */
    private fun performPhonePasswordReset(
        phone: String,
        code: String,
        newPassword: String,
        resetButton: Button,
        progressBar: ProgressBar,
        dialog: androidx.appcompat.app.AlertDialog
    ) {
        resetButton.isEnabled = false
        val originalText = resetButton.text.toString()
        resetButton.text = ""
        progressBar.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 这里需要后端提供手机号重置密码的API，暂时使用相同的接口
                val request = com.tiktok.android_app.network.ResetPasswordRequest(
                    email = phone, // 临时使用email字段存储手机号
                    verificationCode = code,
                    newPassword = newPassword
                )
                val response = userApiService.resetPassword(request)

                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    resetButton.text = originalText
                    resetButton.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val responseData = response.body()?.data
                        if (responseData?.success == true) {
                    UnifiedToast.showSuccessCenter(this@LoginActivity, "密码重置成功", ColorTheme.DARK_TRANSPARENT)
                            dialog.dismiss()
                        } else {
                            UnifiedToast.showCenter(this@LoginActivity, responseData?.message ?: "重置失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        val errorMsg = response.body()?.message ?: "重置失败"
                        UnifiedToast.showErrorCenter(this@LoginActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    progressBar.visibility = View.GONE
                    resetButton.text = originalText
                    resetButton.isEnabled = true

                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 执行用户名密码登录
     */
    private fun performUsernameLogin() {
        val username = etPhoneInput.text.toString().trim()
        val password = etVerificationCode.text.toString() // 这里复用了验证码输入框作为密码输入

        if (username.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入用户名", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (username.length < 3) {
            UnifiedToast.showErrorCenter(this, "用户名长度不能少于3个字符", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (username.length > 12) {
            UnifiedToast.showErrorCenter(this, "用户名长度不能超过12个字符", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (password.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入密码", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (password.length < 6) {
            UnifiedToast.showErrorCenter(this, "密码长度不能少于6个字符", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (password.length > 12) {
            UnifiedToast.showErrorCenter(this, "密码长度不能超过12个字符", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 显示加载状态
        loadingProgress.visibility = View.VISIBLE
        btnLogin.isEnabled = false
        val originalText = btnLogin.text.toString()
        btnLogin.text = ""

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = UsernameLoginRequest(username = username, password = password)
                val response = userApiService.usernameLogin(request)

                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    loadingProgress.visibility = View.GONE
                    btnLogin.text = originalText
                    btnLogin.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val loginData = response.body()?.data
                        if (loginData != null) {
                            // 检查用户状态
                            if (loginData.status == 0) {
                                // 用户已被封禁，显示提示并阻止登录
                                loadingProgress.visibility = View.GONE
                                btnLogin.text = originalText
                                btnLogin.isEnabled = true
                                UnifiedToast.showCenter(this@LoginActivity, "该账号已被封禁", ColorTheme.DARK_TRANSPARENT)
                                return@withContext
                            }

                            // 清空之前的用户信息缓存
                            clearUserInfoCache()

                            // 保存登录状态
                            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                            prefs.edit()
                                .putString("user_token", loginData.token)
                                .putString("user_id", loginData.userId.toString())
                                .putString("username", loginData.username)
                                .apply()

                            // 同时保存到 user_prefs 供 TiktokAdapter 检查登录状态使用
                            val userPrefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                            userPrefs.edit()
                                .putLong("user_id", loginData.userId)
                                .putString("username", loginData.username)
                                .apply()

                            // 跳转到首页
                            val intent = Intent(this@LoginActivity, MainActivity::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            intent.putExtra("login_success_display_name", loginData.nickname ?: loginData.username)
                            startActivity(intent)
                            finish()
                        } else {
                            UnifiedToast.showErrorCenter(this@LoginActivity, "登录失败：响应数据为空", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        // 处理HTTP错误状态码或API错误
                        val errorMsg = when (response.code()) {
                            401 -> {
                                // 从错误响应体解析真实错误信息
                                try {
                                    val errorBodyStr = response.errorBody()?.string()
                                    if (!errorBodyStr.isNullOrEmpty()) {
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBodyStr, ApiResponse::class.java)
                                        errorResponse?.message ?: "账号或密码错误"
                                    } else {
                                        response.body()?.message ?: "账号或密码错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "账号或密码错误"
                                }
                            }
                            400 -> {
                                // 尝试从错误响应体解析验证错误信息
                                try {
                                    val errorBody = response.errorBody()?.string()
                                    if (errorBody != null) {
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBody, com.tiktok.android_app.network.ApiResponse::class.java)
                                        errorResponse?.message ?: "请求参数错误"
                                    } else {
                                        response.body()?.message ?: "请求参数错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "请求参数错误"
                                }
                            }
                            500 -> "服务器内部错误"
                            else -> response.body()?.message ?: "登录失败"
                        }
                        UnifiedToast.showErrorCenter(this@LoginActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    loadingProgress.visibility = View.GONE
                    btnLogin.text = originalText
                    btnLogin.isEnabled = true

                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 执行邮箱登录
     */
    private fun performEmailLogin() {
        val email = etPhoneInput.text.toString().trim()
        val password = etVerificationCode.text.toString() // 这里复用了验证码输入框作为密码输入

        if (email.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入邮箱地址", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            UnifiedToast.showErrorCenter(this, "请输入有效的邮箱地址", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (password.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入密码", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (password.length < 6) {
            UnifiedToast.showErrorCenter(this, "密码长度不能少于6个字符", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (password.length > 12) {
            UnifiedToast.showErrorCenter(this, "密码长度不能超过12个字符", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 显示加载状态
        loadingProgress.visibility = View.VISIBLE
        btnLogin.isEnabled = false
        val originalText = btnLogin.text.toString()
        btnLogin.text = ""

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = EmailLoginRequest(email = email, password = password)
                val response = userApiService.emailLogin(request)

                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    loadingProgress.visibility = View.GONE
                    btnLogin.text = originalText
                    btnLogin.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val loginData = response.body()?.data
                        if (loginData != null) {
                            // 检查用户状态
                            if (loginData.status == 0) {
                                // 用户已被封禁，显示提示并阻止登录
                                UnifiedToast.showCenter(this@LoginActivity, "该账号已被封禁", ColorTheme.DARK_TRANSPARENT)
                                return@withContext
                            }

                            // 清空之前的用户信息缓存
                            clearUserInfoCache()

                            // 保存登录状态
                            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                            prefs.edit()
                                .putString("user_token", loginData.token)
                                .putString("user_id", loginData.userId.toString())
                                .putString("username", loginData.username)
                                .apply()

                            // 同时保存到 user_prefs 供 TiktokAdapter 检查登录状态使用
                            val userPrefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                            userPrefs.edit()
                                .putLong("user_id", loginData.userId)
                                .putString("username", loginData.username)
                                .apply()

                            // 跳转到首页
                            val intent = Intent(this@LoginActivity, MainActivity::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            intent.putExtra("login_success_display_name", loginData.nickname ?: loginData.username)
                            startActivity(intent)
                            finish()
                        } else {
                            UnifiedToast.showErrorCenter(this@LoginActivity, "登录失败：响应数据为空", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        // 处理HTTP错误状态码或API错误
                        android.util.Log.d("LoginActivity", "Email login failed - Code: ${response.code()}, Message: ${response.message()}")

                        // 先解析错误信息，再打印日志（因为errorBody只能读取一次）
                        val errorMsg = when (response.code()) {
                            401 -> {
                                // 从错误响应体解析真实错误信息
                                try {
                                    val errorBodyStr = response.errorBody()?.string()
                                    if (!errorBodyStr.isNullOrEmpty()) {
                                        android.util.Log.d("LoginActivity", "Error body: $errorBodyStr")
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBodyStr, ApiResponse::class.java)
                                        errorResponse?.message ?: "邮箱或密码错误"
                                    } else {
                                        "邮箱或密码错误"
                                    }
                                } catch (e: Exception) {
                                    android.util.Log.e("LoginActivity", "Failed to parse error response: ${e.message}")
                                    "邮箱或密码错误"
                                }
                            }
                            400 -> {
                                // 尝试从错误响应体解析验证错误信息
                                try {
                                    val errorBodyStr = response.errorBody()?.string()
                                    if (!errorBodyStr.isNullOrEmpty()) {
                                        android.util.Log.d("LoginActivity", "Error body: $errorBodyStr")
                                        val errorResponse = com.google.gson.Gson().fromJson(errorBodyStr, ApiResponse::class.java)
                                        errorResponse?.message ?: "请求参数错误"
                                    } else {
                                        response.body()?.message ?: "请求参数错误"
                                    }
                                } catch (e: Exception) {
                                    response.body()?.message ?: "请求参数错误"
                                }
                            }
                            500 -> "服务器内部错误"
                            else -> response.body()?.message ?: "登录失败"
                        }
                        UnifiedToast.showErrorCenter(this@LoginActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    loadingProgress.visibility = View.GONE
                    btnLogin.text = originalText
                    btnLogin.isEnabled = true

                    UnifiedToast.showErrorCenter(this@LoginActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 根据登录模式配置UI
     */
    private fun configureUIForLoginMode() {
        when (currentLoginMode) {
            LoginMode.PHONE -> {
                // 手机号验证码登录（默认）
                etPhoneInput.hint = "请输入手机号"
                etPhoneInput.inputType = android.text.InputType.TYPE_CLASS_PHONE
                etPhoneInput.gravity = android.view.Gravity.CENTER
                etVerificationCode.hint = "请输入验证码"
                etVerificationCode.inputType = android.text.InputType.TYPE_CLASS_NUMBER
                etVerificationCode.gravity = android.view.Gravity.CENTER
                etVerificationCode.visibility = View.VISIBLE
                // 设置验证码输入框最大长度为4位
                etVerificationCode.filters = arrayOf(android.text.InputFilter.LengthFilter(4))
                btnSendCode.visibility = View.VISIBLE
                ivPasswordToggleLogin.visibility = View.GONE
                btnLogin.text = "登录"
            }
            LoginMode.USERNAME -> {
                // 用户名密码登录
                etPhoneInput.hint = "请输入用户名"
                etPhoneInput.inputType = android.text.InputType.TYPE_CLASS_TEXT
                etPhoneInput.gravity = android.view.Gravity.CENTER
                etVerificationCode.hint = "请输入密码"
                etVerificationCode.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                etVerificationCode.gravity = android.view.Gravity.CENTER
                etVerificationCode.visibility = View.VISIBLE
                // 移除密码输入框的长度限制
                etVerificationCode.filters = arrayOf()
                // 强制刷新输入框显示
                val currentText = etVerificationCode.text.toString()
                val currentSelection = etVerificationCode.selectionStart
                etVerificationCode.post {
                    etVerificationCode.setText(currentText)
                    etVerificationCode.setSelection(currentSelection)
                }
                btnSendCode.visibility = View.GONE
                ivPasswordToggleLogin.visibility = View.VISIBLE
                // 重置为隐藏密码状态
                ivPasswordToggleLogin.setImageResource(R.drawable.ic_visibility_off)
                btnLogin.text = "登录"
            }
            LoginMode.EMAIL -> {
                // 邮箱登录
                etPhoneInput.hint = "请输入邮箱地址"
                etPhoneInput.inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                etPhoneInput.gravity = android.view.Gravity.CENTER
                etVerificationCode.hint = "请输入密码"
                etVerificationCode.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                etVerificationCode.gravity = android.view.Gravity.CENTER
                etVerificationCode.visibility = View.VISIBLE
                // 移除密码输入框的长度限制
                etVerificationCode.filters = arrayOf()
                // 强制刷新输入框显示
                val currentText = etVerificationCode.text.toString()
                val currentSelection = etVerificationCode.selectionStart
                etVerificationCode.post {
                    etVerificationCode.setText(currentText)
                    etVerificationCode.setSelection(currentSelection)
                }
                btnSendCode.visibility = View.GONE
                ivPasswordToggleLogin.visibility = View.VISIBLE
                // 重置为隐藏密码状态
                ivPasswordToggleLogin.setImageResource(R.drawable.ic_visibility_off)
                btnLogin.text = "登录"
            }
        }
    }

    /**
     * 切换密码可见性
     */
    private fun togglePasswordVisibility(editText: EditText, toggleButton: ImageView) {
        // 判断当前是否为隐藏密码状态
        val isPasswordHidden = editText.inputType == (android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)

        // 保存当前文本和光标位置
        val text = editText.text.toString()
        val selectionStart = editText.selectionStart
        val selectionEnd = editText.selectionEnd

        if (isPasswordHidden) {
            // 显示密码
            editText.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            toggleButton.setImageResource(R.drawable.ic_visibility)
        } else {
            // 隐藏密码
            editText.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            toggleButton.setImageResource(R.drawable.ic_visibility_off)
        }

        // 使用post方法延迟执行，强制刷新显示
        editText.post {
            editText.setText(text)
            editText.setSelection(selectionStart, selectionEnd)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // 停止倒计时，避免内存泄漏
        stopCountdown()
    }

    /**
     * 处理返回键
     * 如果是从封禁页面进入的LoginActivity，直接跳转到MainActivity首页
     */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (intent?.getBooleanExtra("from_ban", false) == true) {
            // 从封禁重定向过来的，直接跳转到MainActivity首页，不停留在登录页
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        } else {
            super.onBackPressed()
        }
    }
}


