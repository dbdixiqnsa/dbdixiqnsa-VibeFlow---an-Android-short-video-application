package com.tiktok.android_app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tiktok.android_app.network.*
import com.tiktok.android_app.utils.RegistrationErrorHandler
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RegisterActivity : AppCompatActivity() {

    private lateinit var etUsernameRegister: EditText
    private lateinit var etPasswordRegister: EditText
    private lateinit var etConfirmPasswordRegister: EditText
    private lateinit var etEmailRegister: EditText
    private lateinit var etPhoneRegister: EditText
    private lateinit var etVerificationCodeRegister: EditText
    private lateinit var verificationCodeContainer: LinearLayout
    private lateinit var btnSendCodeRegister: TextView
    private lateinit var btnRegister: Button
    private lateinit var loadingProgressRegister: ProgressBar
    private lateinit var ivPasswordToggle: ImageView
    private lateinit var ivConfirmPasswordToggle: ImageView
    private lateinit var userApiService: UserApiService


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        // 设置状态栏图标为深色
        try {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = true
        } catch (e: Exception) {
            // 兼容低版本或异常情况
        }

        initializeViews()
        setupListeners()
        initializeApiService()
        setupAgreementText()
    }

    private fun initializeViews() {
        etUsernameRegister = findViewById(R.id.etUsernameRegister)
        etPasswordRegister = findViewById(R.id.etPasswordRegister)
        etConfirmPasswordRegister = findViewById(R.id.etConfirmPasswordRegister)
        etEmailRegister = findViewById(R.id.etEmailRegister)
        etPhoneRegister = findViewById(R.id.etPhoneRegister)
        etVerificationCodeRegister = findViewById(R.id.etVerificationCodeRegister)
        verificationCodeContainer = findViewById(R.id.verificationCodeContainer)
        btnSendCodeRegister = findViewById(R.id.btnSendCodeRegister)
        btnRegister = findViewById(R.id.btnRegister)
        loadingProgressRegister = findViewById(R.id.loadingProgressRegister)
        ivPasswordToggle = findViewById(R.id.ivPasswordToggle)
        ivConfirmPasswordToggle = findViewById(R.id.ivConfirmPasswordToggle)

        val btnClose = findViewById<TextView>(R.id.btnCloseRegister)
        val tvHelp = findViewById<TextView>(R.id.tvHelpRegister)
        val tvGoToLogin = findViewById<TextView>(R.id.tvGoToLogin)
        val cbAgreeContainer = findViewById<FrameLayout>(R.id.cbAgreeRegisterContainer)
        val cbAgree = findViewById<CustomCheckBox>(R.id.cbAgreeRegister)

        // 重置验证码状态（每次进入页面都清理）
        resetVerificationCodeState()

        // 检查是否有正在进行的倒计时（已禁用，每次都重置）
        // checkAndRestoreCountdownState()

        btnClose.setOnClickListener { finish() }
        tvHelp.setOnClickListener {
            try {
                val intent = Intent(this, HelpActivity::class.java)
                startActivity(intent)
            } catch (e: Exception) {
                UnifiedToast.showErrorCenter(this, "无法打开帮助页面", ColorTheme.DARK_TRANSPARENT)
            }
        }
        tvGoToLogin.setOnClickListener {
            // 返回到登录页面
            val intent = Intent(this, LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            startActivity(intent)
            finish()
        }

        cbAgreeContainer.setOnClickListener {
            cbAgree.toggle()
        }
    }

    private fun setupListeners() {
        btnSendCodeRegister.setOnClickListener {
            sendRegisterVerificationCode()
        }

        // 密码可见性切换
        ivPasswordToggle.setOnClickListener {
            togglePasswordVisibility(etPasswordRegister, ivPasswordToggle)
        }

        // 确认密码可见性切换
        ivConfirmPasswordToggle.setOnClickListener {
            togglePasswordVisibility(etConfirmPasswordRegister, ivConfirmPasswordToggle)
        }

        btnRegister.setOnClickListener {
            performRegistration()
        }
    }

    private fun initializeApiService() {
        // 初始化API客户端
        ApiClient.init(this)
        userApiService = ApiClient.createService(UserApiService::class.java)
    }

    private fun setupAgreementText() {
        try {
            val tvAgreeText = findViewById<TextView>(R.id.tvAgreeTextRegister)
            val agreeFull = tvAgreeText.text.toString()
            val spannable = SpannableString(agreeFull)
            val p1 = agreeFull.indexOf("用户协议")
            val p2 = agreeFull.indexOf("隐私政策")
            val linkColor = ForegroundColorSpan(resources.getColor(R.color.follow_blue))
            if (p1 >= 0) {
                spannable.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        val intent = Intent(this@RegisterActivity, PolicyActivity::class.java)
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
                        val intent = Intent(this@RegisterActivity, PolicyActivity::class.java)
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
    }


    private fun sendRegisterVerificationCode() {
        val phone = etPhoneRegister.text.toString().trim()
        if (!phone.matches(Regex("^1\\d{10}$"))) {
            UnifiedToast.showErrorCenter(this, "请输入有效的11位手机号", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 显示滑动验证弹窗
        val slideDialog = SlideVerificationDialog(this) { verificationCode ->
            // 验证完成后发送验证码
            android.util.Log.d("RegisterActivity", "Slide verification callback called with code: $verificationCode")
            sendVerificationCodeAfterSlide(phone, verificationCode)
        }
        slideDialog.showWithAnimation()
    }

    private fun sendVerificationCodeAfterSlide(phone: String, verificationCode: String) {
        android.util.Log.d("RegisterActivity", "sendVerificationCodeAfterSlide called with phone: $phone, code: $verificationCode")

        // 清除之前的验证码状态，确保状态一致
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        prefs.edit()
            .remove("register_verification_time")
            .remove("register_verification_code")
            .apply()

        // 直接生成模拟验证码，不发送网络请求
        val simulatedCode = generateSimulatedVerificationCode()
        android.util.Log.d("RegisterActivity", "Generated simulated verification code: $simulatedCode")

        // 显示成功提示
        UnifiedToast.showSuccessCenter(this@RegisterActivity, "验证码发送成功", ColorTheme.DARK_TRANSPARENT)

        // 保存验证码信息（不保存手机号）
        prefs.edit()
            .putLong("register_verification_time", System.currentTimeMillis())
            .putString("register_verification_code", simulatedCode)
            .apply()

        // 显示验证码在界面上
        showVerificationCode(simulatedCode)

        // 开始倒计时
        android.util.Log.d("RegisterActivity", "About to call startRegisterCountdown")
        startRegisterCountdown()
    }

    /**
     * 生成模拟验证码
     */
    private fun generateSimulatedVerificationCode(): String {
        return kotlin.random.Random.nextInt(100000, 999999).toString()
    }

    private fun showVerificationCode(code: String) {
        android.util.Log.d("RegisterActivity", "showVerificationCode called with code: $code")
        // 显示验证码容器
        val verificationContainer = findViewById<LinearLayout>(R.id.verificationCodeDisplayContainer)
        val tvCodeDisplay = findViewById<TextView>(R.id.tvVerificationCodeDisplay)

        android.util.Log.d("RegisterActivity", "verificationContainer found: ${verificationContainer != null}")
        android.util.Log.d("RegisterActivity", "tvCodeDisplay found: ${tvCodeDisplay != null}")

        verificationContainer?.visibility = View.VISIBLE
        tvCodeDisplay?.apply {
            text = code
            android.util.Log.d("RegisterActivity", "Verification code displayed: $code")
        } ?: android.util.Log.e("RegisterActivity", "tvCodeDisplay is null!")
    }

    /**
     * 重置验证码状态
     */
    private fun resetVerificationCodeState() {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        prefs.edit()
            .remove("register_verification_time")
            .remove("register_verification_code")
            .apply()

        // 只隐藏验证码显示区域，保留输入框和发送按钮
        hideVerificationCodeDisplay()

        // 重置发送验证码按钮状态（显示"获取验证码"）
        btnSendCodeRegister.isEnabled = true
        btnSendCodeRegister.text = "获取验证码"
        btnSendCodeRegister.setTextColor(resources.getColor(R.color.follow_blue))
    }

    /**
     * 检查并恢复倒计时状态
     */
    private fun checkAndRestoreCountdownState() {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val storedTime = prefs.getLong("register_verification_time", 0)
        val storedCode = prefs.getString("register_verification_code", null)

        if (storedTime > 0 && storedCode != null) {
            val currentTime = System.currentTimeMillis()
            val elapsedTime = (currentTime - storedTime) / 1000 // 转换为秒

            if (elapsedTime < 60) {
                // 还有剩余倒计时时间
                val remainingTime = 60 - elapsedTime.toInt()
                startCountdownWithRemainingTime(remainingTime)

                // 显示验证码和输入框
                showVerificationCode(storedCode)
                verificationCodeContainer.visibility = View.VISIBLE
                android.util.Log.d("RegisterActivity", "Verification code input container restored")
            } else {
                // 倒计时已过期，清理数据
                prefs.edit()
                    .remove("register_verification_time")
                    .remove("register_verification_code")
                    .apply()
            }
        }
    }

    /**
     * 从指定剩余时间开始倒计时
     */
    private fun startCountdownWithRemainingTime(remainingSeconds: Int) {
        btnSendCodeRegister.isEnabled = false
        var countdown = remainingSeconds

        val handler = Handler(Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                if (countdown > 0) {
                    btnSendCodeRegister.text = "${countdown}s"
                    btnSendCodeRegister.setTextColor(resources.getColor(android.R.color.darker_gray))
                    countdown--
                    handler.postDelayed(this, 1000)
                } else {
                    resetRegisterSendCodeButton()
                }
            }
        }
        handler.post(runnable)
    }

    private fun startRegisterCountdown() {
        android.util.Log.d("RegisterActivity", "startRegisterCountdown called")
        android.util.Log.d("RegisterActivity", "btnSendCodeRegister is null: ${btnSendCodeRegister == null}")

        runOnUiThread {
            android.util.Log.d("RegisterActivity", "Running countdown on UI thread")

            // 显示验证码输入框
            verificationCodeContainer.visibility = View.VISIBLE
            android.util.Log.d("RegisterActivity", "Verification code input container shown")

            btnSendCodeRegister.isEnabled = false
            android.util.Log.d("RegisterActivity", "Button disabled")

            var countdown = 60
            android.util.Log.d("RegisterActivity", "Initial countdown value: $countdown")

            val handler = Handler(Looper.getMainLooper())
            val runnable = object : Runnable {
                override fun run() {
                    android.util.Log.d("RegisterActivity", "Countdown runnable executed, countdown: $countdown")
                    if (countdown > 0) {
                        val countdownText = "${countdown}s"
                        android.util.Log.d("RegisterActivity", "Setting button text to: $countdownText")
                        btnSendCodeRegister.text = countdownText
                        btnSendCodeRegister.setTextColor(resources.getColor(android.R.color.darker_gray))
                        countdown--
                        handler.postDelayed(this, 1000)
                    } else {
                        android.util.Log.d("RegisterActivity", "Countdown finished, resetting button")
                        resetRegisterSendCodeButton()
                    }
                }
            }
            handler.post(runnable)
        }
    }

    private fun resetRegisterSendCodeButton() {
        btnSendCodeRegister.isEnabled = true
        btnSendCodeRegister.text = "获取验证码"
        btnSendCodeRegister.setTextColor(resources.getColor(R.color.follow_blue))

        // 倒计时结束后只隐藏验证码显示区域，保留输入框和发送按钮
        hideVerificationCodeDisplay()
        android.util.Log.d("RegisterActivity", "Verification code display area hidden")
    }

    /**
     * 隐藏验证码显示区域（只隐藏显示区域，不隐藏输入框和发送按钮）
     */
    private fun hideVerificationCodeDisplay() {
        val verificationContainer = findViewById<LinearLayout>(R.id.verificationCodeDisplayContainer)
        verificationContainer?.visibility = View.GONE

        // 清除存储的验证码信息
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        prefs.edit()
            .remove("register_verification_time")
            .remove("register_verification_code")
            .apply()
    }

    /**
     * 隐藏验证码显示区域和输入框
     */
    private fun hideVerificationCode() {
        val verificationContainer = findViewById<LinearLayout>(R.id.verificationCodeDisplayContainer)
        verificationContainer?.visibility = View.GONE

        // 同时隐藏验证码输入框
        verificationCodeContainer.visibility = View.GONE

        // 清除存储的验证码信息
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        prefs.edit()
            .remove("register_verification_time")
            .remove("register_verification_code")
            .apply()
    }

    private fun performRegistration() {
        val username = etUsernameRegister.text.toString().trim()
        val phone = etPhoneRegister.text.toString().trim()
        val password = etPasswordRegister.text.toString()
        val confirmPassword = etConfirmPasswordRegister.text.toString()
        val email = etEmailRegister.text.toString().trim()

        // 验证必填字段
        if (username.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入用户名", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (username.length < 3 || username.length > 12) {
            UnifiedToast.showErrorCenter(this, "用户名长度应为3-12个字符", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (phone.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入手机号", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (!phone.matches(Regex("^1\\d{10}$"))) {
            UnifiedToast.showErrorCenter(this, "请输入有效的11位手机号", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (password.length < 6 || password.length > 12) {
            UnifiedToast.showErrorCenter(this, "密码长度必须在6-12个字符之间", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (password != confirmPassword) {
            UnifiedToast.showErrorCenter(this, "两次输入的密码不一致", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 验证邮箱（如果填写了）
        if (email.isNotEmpty() && !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            UnifiedToast.showErrorCenter(this, "请输入有效的邮箱地址", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 验证验证码
        if (verificationCodeContainer.visibility == View.VISIBLE) {
            val verificationCode = etVerificationCodeRegister.text.toString().trim()
            if (verificationCode.isEmpty()) {
                UnifiedToast.showErrorCenter(this, "请输入验证码", ColorTheme.DARK_TRANSPARENT)
                return
            }

            if (verificationCode.length != 6) {
                UnifiedToast.showErrorCenter(this, "请输入6位验证码", ColorTheme.DARK_TRANSPARENT)
                return
            }

            // 验证验证码是否正确（这里可以添加更复杂的验证逻辑）
            if (!isVerificationCodeValid(verificationCode)) {
                UnifiedToast.showErrorCenter(this, "验证码错误或已过期", ColorTheme.DARK_TRANSPARENT)
                return
            }
        }

        // 检查用户协议勾选
        if (!findViewById<CustomCheckBox>(R.id.cbAgreeRegister).isChecked) {
            showAgreementDialog()
            return
        }

        // 执行统一注册
        performUnifiedRegistration(username, phone, password, email)
    }

    /**
     * 执行统一注册
     */
    /**
     * 提取HTTP错误响应中的错误消息
     */
    private fun extractErrorMessage(response: retrofit2.Response<*>): String {
        return try {
            // 首先尝试从正常的响应体获取
            if (response.body() != null) {
                (response.body() as? ApiResponse<*>)?.message ?: "注册失败"
            } else {
                // 尝试从errorBody解析JSON
                val errorBody = response.errorBody()?.string()
                if (errorBody != null && errorBody.isNotEmpty()) {
                    // 简单的JSON解析，提取message字段
                    val messagePattern = "\"message\"\\s*:\\s*\"([^\"]+)\"".toRegex()
                    val match = messagePattern.find(errorBody)
                    match?.groupValues?.get(1) ?: errorBody
                } else {
                    "注册失败"
                }
            }
        } catch (e: Exception) {
            "注册失败"
        }
    }

    private fun performUnifiedRegistration(username: String, phone: String, password: String, email: String) {
        // 显示加载动画
        btnRegister.isEnabled = false
        val originalText = btnRegister.text.toString()
        btnRegister.text = ""
        loadingProgressRegister.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.IO).launch {
            try {
                android.util.Log.d("RegisterActivity", "Calling unified register API with username: $username, phone: $phone")
                val request = UserRegisterRequest(
                    username = username,
                    password = password,
                    email = if (email.isNotEmpty()) email else null,
                    phone = phone,
                    nickname = null // 让后端自动生成
                )
                val response = userApiService.register(request)

                withContext(Dispatchers.Main) {
                    android.util.Log.d("RegisterActivity", "unified register response - isSuccessful: ${response.isSuccessful}, code: ${response.code()}")
                    // 隐藏加载进度条，恢复按钮文本
                    loadingProgressRegister.visibility = View.GONE
                    btnRegister.text = originalText
                    btnRegister.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val registerData = response.body()?.data
                        if (registerData != null) {
                            // 使用封装好的深色透明居中提示
                            UnifiedToast.showCenter(this@RegisterActivity, "注册成功！", ColorTheme.DARK_TRANSPARENT)

                            // 保存登录状态到 app_prefs
                            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                            prefs.edit()
                                .putString("user_token", registerData.token)
                                .putString("user_id", registerData.userId.toString())
                                .putString("username", registerData.username)
                                .apply()

                            // 同时保存到 user_prefs 供 TiktokAdapter 检查登录状态使用
                            val userPrefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                            userPrefs.edit()
                                .putLong("user_id", registerData.userId)
                                .putString("username", registerData.username)
                                .apply()

                            // 跳转到首页
                            val intent = Intent(this@RegisterActivity, MainActivity::class.java)
                            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            startActivity(intent)
                            finish()
                        } else {
                            UnifiedToast.showErrorCenter(this@RegisterActivity, "注册失败：响应数据为空", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        // 处理HTTP错误响应
                        val errorMessage = extractErrorMessage(response)
                        RegistrationErrorHandler.handleRegistrationError(this@RegisterActivity, errorMessage)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // 隐藏加载进度条，恢复按钮文本
                    loadingProgressRegister.visibility = View.GONE
                    btnRegister.text = originalText
                    btnRegister.isEnabled = true

                    RegistrationErrorHandler.handleNetworkError(this@RegisterActivity, e)
                }
            }
        }
    }



    private fun showAgreementDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_agreement, null)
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
                    val intent = Intent(this@RegisterActivity, PolicyActivity::class.java)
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
                    val intent = Intent(this@RegisterActivity, PolicyActivity::class.java)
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
        alertDialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        try {
            val widthPx = (resources.displayMetrics.density * 320).toInt()
            alertDialog.window?.setLayout(widthPx, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        } catch (_: Exception) {}

        btnAgree.setOnClickListener {
            findViewById<CustomCheckBox>(R.id.cbAgreeRegister).isChecked = true
            alertDialog.dismiss()
            performRegistration()
        }

        tvDisagree.setOnClickListener {
            alertDialog.dismiss()
        }
    }

    /**
     * 切换密码可见性
     */
    private fun togglePasswordVisibility(editText: EditText, toggleButton: ImageView) {
        val isPasswordVisible = editText.inputType != (android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)

        if (isPasswordVisible) {
            // 显示密码
            editText.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            toggleButton.setImageResource(R.drawable.ic_visibility)
        } else {
            // 隐藏密码
            editText.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            toggleButton.setImageResource(R.drawable.ic_visibility_off)
        }

        // 保持光标在末尾
        editText.setSelection(editText.text.length)
    }

    /**
     * 验证验证码是否有效（内容和时间）
     */
    private fun isVerificationCodeValid(inputCode: String): Boolean {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val storedCode = prefs.getString("register_verification_code", null)
        val storedTime = prefs.getLong("register_verification_time", 0)

        if (storedCode == null || storedTime == 0L) {
            return false // 没有存储的验证码或时间戳
        }

        // 验证内容
        if (storedCode != inputCode) {
            return false // 验证码不匹配
        }

        // 验证时间（60秒内有效）
        val currentTime = System.currentTimeMillis()
        val elapsedTime = (currentTime - storedTime) / 1000 // 转换为秒

        return elapsedTime <= 60 // 60秒内有效
    }

    /**
     * 验证验证码是否有效（仅时间，用于兼容性）
     */
    private fun isVerificationCodeValid(): Boolean {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val storedTime = prefs.getLong("register_verification_time", 0)

        if (storedTime == 0L) {
            return false // 没有存储的时间戳
        }

        val currentTime = System.currentTimeMillis()
        val elapsedTime = (currentTime - storedTime) / 1000 // 转换为秒

        return elapsedTime <= 60 // 60秒内有效
    }
}
