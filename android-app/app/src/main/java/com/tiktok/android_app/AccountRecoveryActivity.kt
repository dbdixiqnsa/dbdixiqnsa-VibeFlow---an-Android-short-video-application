package com.tiktok.android_app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tiktok.android_app.network.AccountRecoveryRequest
import com.tiktok.android_app.network.AccountRecoveryResponse
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.CheckPhoneExistsRequest
import com.tiktok.android_app.network.CheckEmailExistsRequest
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * 账号找回页面
 * 支持手机号和邮箱找回，验证成功后显示账号密码
 */
class AccountRecoveryActivity : AppCompatActivity() {

    private enum class RecoveryMode {
        PHONE,   // 手机号找回
        EMAIL    // 邮箱找回
    }

    private var currentMode = RecoveryMode.PHONE

    private lateinit var btnBack: ImageView
    private lateinit var tvTabPhone: TextView
    private lateinit var tvTabEmail: TextView
    private lateinit var tvHint: TextView
    private lateinit var etPhoneOrEmail: EditText
    private lateinit var btnVerify: Button
    private lateinit var etVerificationCode: EditText
    private lateinit var etNewPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var btnSendCode: TextView
    private lateinit var tvVerificationCodeDisplay: TextView
    private lateinit var btnRecover: Button
    private lateinit var resultContainer: LinearLayout
    private lateinit var tvRecoveredUsername: TextView
    private lateinit var tvRecoveredPassword: TextView
    private lateinit var ivPasswordToggle: ImageView
    private lateinit var btnGoLogin: Button

    private var isCodeVerified = false
    private var isPasswordVisible = false

    private val userApiService = ApiClient.createService(UserApiService::class.java)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_account_recovery)

        initViews()
        setupListeners()
        setupStatusBar()
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnAccountRecoveryBack)
        tvTabPhone = findViewById(R.id.tvTabPhone)
        tvTabEmail = findViewById(R.id.tvTabEmail)
        tvHint = findViewById(R.id.tvHint)
        etPhoneOrEmail = findViewById(R.id.etPhoneOrEmail)
        btnVerify = findViewById(R.id.btnVerify)
        etVerificationCode = findViewById(R.id.etVerificationCode)
        etNewPassword = findViewById(R.id.etNewPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        btnSendCode = findViewById(R.id.btnSendCode)
        tvVerificationCodeDisplay = findViewById(R.id.tvVerificationCodeDisplay)
        btnRecover = findViewById(R.id.btnRecover)
        resultContainer = findViewById(R.id.resultContainer)
        tvRecoveredUsername = findViewById(R.id.tvRecoveredUsername)
        tvRecoveredPassword = findViewById(R.id.tvRecoveredPassword)
        ivPasswordToggle = findViewById(R.id.ivPasswordToggle)
        btnGoLogin = findViewById(R.id.btnGoLogin)
    }

    private fun setupListeners() {
        btnBack.setOnClickListener {
            finish()
        }

        tvTabPhone.setOnClickListener {
            switchMode(RecoveryMode.PHONE)
        }

        tvTabEmail.setOnClickListener {
            switchMode(RecoveryMode.EMAIL)
        }

        btnSendCode.setOnClickListener {
            sendVerificationCode()
        }

        btnVerify.setOnClickListener {
            verifyCode()
        }

        btnRecover.setOnClickListener {
            recoverAccount()
        }

        ivPasswordToggle.setOnClickListener {
            togglePasswordVisibility()
        }

        btnGoLogin.setOnClickListener {
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
            finish()
        }
    }

    private fun setupStatusBar() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = true
        } catch (e: Exception) {
            // ignore
        }
        try {
            window.statusBarColor = ContextCompat.getColor(this, R.color.light_gray)
        } catch (_: Exception) {}
    }

    private fun switchMode(mode: RecoveryMode) {
        currentMode = mode
        resetVerificationState()

        when (mode) {
            RecoveryMode.PHONE -> {
                tvTabPhone.setTextColor(ContextCompat.getColor(this, android.R.color.white))
                tvTabPhone.setBackgroundResource(R.drawable.tab_selected_background)
                tvTabEmail.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))
                tvTabEmail.setBackgroundResource(R.drawable.tab_unselected_background)

                tvHint.text = "请输入您的手机号，系统将发送验证码到该手机号"
                etPhoneOrEmail.hint = "请输入手机号"
                etPhoneOrEmail.inputType = InputType.TYPE_CLASS_PHONE
            }
            RecoveryMode.EMAIL -> {
                tvTabEmail.setTextColor(ContextCompat.getColor(this, android.R.color.white))
                tvTabEmail.setBackgroundResource(R.drawable.tab_selected_background)
                tvTabPhone.setTextColor(ContextCompat.getColor(this, android.R.color.darker_gray))
                tvTabPhone.setBackgroundResource(R.drawable.tab_unselected_background)

                tvHint.text = "请输入您的邮箱地址，系统将发送验证码到该邮箱"
                etPhoneOrEmail.hint = "请输入邮箱地址"
                etPhoneOrEmail.inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            }
        }

        etPhoneOrEmail.text?.clear()
        etVerificationCode.text?.clear()
    }

    private fun sendVerificationCode() {
        val input = etPhoneOrEmail.text.toString().trim()

        if (input.isEmpty()) {
            if (currentMode == RecoveryMode.PHONE) {
                UnifiedToast.showErrorCenter(this, "请输入手机号", ColorTheme.DARK_TRANSPARENT)
            } else {
                UnifiedToast.showErrorCenter(this, "请输入邮箱地址", ColorTheme.DARK_TRANSPARENT)
            }
            return
        }

        if (currentMode == RecoveryMode.EMAIL) {
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(input).matches()) {
                UnifiedToast.showErrorCenter(this, "请输入有效的邮箱地址", ColorTheme.DARK_TRANSPARENT)
                return
            }
        }

        // 先验证手机号/邮箱是否存在于数据库中
        checkAccountExists(input)
    }

    private fun checkAccountExists(input: String) {
        btnSendCode.isEnabled = false

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = if (currentMode == RecoveryMode.PHONE) {
                    userApiService.checkPhoneExists(CheckPhoneExistsRequest(input))
                } else {
                    userApiService.checkEmailExists(CheckEmailExistsRequest(input))
                }

                withContext(Dispatchers.Main) {
                    btnSendCode.isEnabled = true

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val exists = response.body()?.data ?: false
                        if (exists) {
                            // 账号存在，发送验证码
                            sendVerificationCodeToUser(input)
                        } else {
                            // 账号不存在
                            if (currentMode == RecoveryMode.PHONE) {
                                UnifiedToast.showErrorCenter(this@AccountRecoveryActivity, "该手机号未注册", ColorTheme.DARK_TRANSPARENT)
                            } else {
                                UnifiedToast.showErrorCenter(this@AccountRecoveryActivity, "该邮箱未注册", ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    } else {
                        val errorMessage = response.body()?.message ?: "验证失败，请稍后重试"
                        UnifiedToast.showErrorCenter(this@AccountRecoveryActivity, errorMessage, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e("AccountRecovery", "Check account error: ${e.message}")
                withContext(Dispatchers.Main) {
                    btnSendCode.isEnabled = true
                    UnifiedToast.showErrorCenter(this@AccountRecoveryActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun sendVerificationCodeToUser(input: String) {
        // 生成模拟验证码
        val simulatedCode = generateSimulatedVerificationCode()
        Log.d("AccountRecovery", "Generated verification code: $simulatedCode")

        // 保存验证码信息
        val prefs = getSharedPreferences("account_recovery_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("account_recovery_code", simulatedCode)
            .putString("account_recovery_input", input)
            .putLong("account_recovery_time", System.currentTimeMillis())
            .apply()

        // 显示验证码
        showVerificationCode(simulatedCode)

        UnifiedToast.showSuccessCenter(this, "验证码发送成功", ColorTheme.DARK_TRANSPARENT)

        // 开始倒计时
        startCountdown()
    }

    private fun recoverAccount() {
        val input = etPhoneOrEmail.text.toString().trim()
        val code = etVerificationCode.text.toString().trim()
        val newPassword = etNewPassword.text.toString().trim()
        val confirmPassword = etConfirmPassword.text.toString().trim()

        if (!isCodeVerified) {
            UnifiedToast.showErrorCenter(this, "请先完成验证码验证", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (newPassword.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入新密码", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (newPassword.length < 6 || newPassword.length > 12) {
            UnifiedToast.showErrorCenter(this, "密码长度必须在6-12个字符之间", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (confirmPassword.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请确认新密码", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (newPassword != confirmPassword) {
            UnifiedToast.showErrorCenter(this, "两次输入的密码不一致", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 调用后端API修改密码
        recoverAccountFromServer(input, etVerificationCode.text.toString().trim(), newPassword)
    }

    private fun verifyCode() {
        val input = etPhoneOrEmail.text.toString().trim()
        val code = etVerificationCode.text.toString().trim()

        if (input.isEmpty()) {
            if (currentMode == RecoveryMode.PHONE) {
                UnifiedToast.showErrorCenter(this, "请输入手机号", ColorTheme.DARK_TRANSPARENT)
            } else {
                UnifiedToast.showErrorCenter(this, "请输入邮箱地址", ColorTheme.DARK_TRANSPARENT)
            }
            return
        }

        if (code.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入验证码", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (code.length != 4 || !code.matches(Regex("\\d{4}"))) {
            UnifiedToast.showErrorCenter(this, "请输入4位数字验证码", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 验证验证码
        if (!validateVerificationCode(input, code)) {
            UnifiedToast.showErrorCenter(this, "验证码错误或已过期", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 验证码验证成功
        isCodeVerified = true
        showPasswordInput()
    }

    private fun showPasswordInput() {
        // 隐藏验证按钮，显示密码输入和修改密码按钮
        btnVerify.visibility = View.GONE
        etNewPassword.visibility = View.VISIBLE
        etConfirmPassword.visibility = View.VISIBLE
        btnRecover.visibility = View.VISIBLE

        // 显示验证成功提示
        tvVerificationCodeDisplay.text = "验证码验证成功，请设置新密码"
        tvVerificationCodeDisplay.setTextColor(0xFF4CAF50.toInt()) // 绿色
        tvVerificationCodeDisplay.visibility = View.VISIBLE
    }

    private fun recoverAccountFromServer(input: String, code: String, newPassword: String) {
        btnRecover.isEnabled = false
        btnRecover.text = "正在修改..."

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val request = AccountRecoveryRequest(
                    phone = if (currentMode == RecoveryMode.PHONE) input else null,
                    email = if (currentMode == RecoveryMode.EMAIL) input else null,
                    verificationCode = code,
                    newPassword = newPassword
                )

                val response = if (currentMode == RecoveryMode.PHONE) {
                    userApiService.recoverAccountByPhone(request)
                } else {
                    userApiService.recoverAccountByEmail(request)
                }

                withContext(Dispatchers.Main) {
                    btnRecover.isEnabled = true
                    btnRecover.text = "修改密码"

                    if (response.isSuccessful && response.body()?.code == 200) {
                        val accountData = response.body()?.data
                        if (accountData != null) {
                            showPasswordResetSuccess(accountData.username, newPassword)
                        } else {
                            UnifiedToast.showErrorCenter(this@AccountRecoveryActivity, "修改密码失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        val errorMessage = response.body()?.message ?: "修改密码失败"
                        UnifiedToast.showErrorCenter(this@AccountRecoveryActivity, errorMessage, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e("AccountRecovery", "API error: ${e.message}")
                withContext(Dispatchers.Main) {
                    btnRecover.isEnabled = true
                    btnRecover.text = "修改密码"
                    // API调用失败时显示错误
                    UnifiedToast.showErrorCenter(this@AccountRecoveryActivity, "网络错误，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun validateVerificationCode(input: String, code: String): Boolean {
        val prefs = getSharedPreferences("account_recovery_prefs", Context.MODE_PRIVATE)
        val storedCode = prefs.getString("account_recovery_code", "")
        val storedInput = prefs.getString("account_recovery_input", "")
        val storedTime = prefs.getLong("account_recovery_time", 0)

        Log.d("AccountRecovery", "Validating code - Input: input='$input', code='$code'")
        Log.d("AccountRecovery", "Stored data - code='$storedCode', input='$storedInput', time=$storedTime")

        if (storedCode.isNullOrEmpty() || storedTime == 0L) {
            Log.d("AccountRecovery", "No stored verification code found")
            return false
        }

        // 检查验证码是否过期（60秒内有效）
        val currentTime = System.currentTimeMillis()
        val timeDiff = currentTime - storedTime
        Log.d("AccountRecovery", "Time difference: ${timeDiff}ms")

        if (timeDiff > 60 * 1000) {
            Log.d("AccountRecovery", "Code expired")
            return false
        }

        // 验证验证码和输入是否匹配
        val codeMatch = storedCode == code && storedInput == input
        Log.d("AccountRecovery", "Validation result - code match: $codeMatch")

        return codeMatch
    }

    private fun findAccountByInput(input: String): Pair<String, String>? {
        // 这里可以从本地存储或模拟数据中查找账号信息
        // 暂时使用模拟数据
        val prefs = getSharedPreferences("account_recovery_data", Context.MODE_PRIVATE)

        // 尝试从存储的用户数据中查找
        val storedUsername = prefs.getString("username_$input", null)
        val storedPassword = prefs.getString("password_$input", null)

        if (storedUsername != null && storedPassword != null) {
            return Pair(storedUsername, storedPassword)
        }

        return null
    }

    private fun showAccountResult(username: String, password: String) {
        resultContainer.visibility = View.VISIBLE
        tvRecoveredUsername.text = username
        // 先保存原始密码到tag，然后显示密文
        tvRecoveredPassword.tag = password
        tvRecoveredPassword.text = "********"
        isPasswordVisible = false
        ivPasswordToggle.setImageResource(R.drawable.ic_visibility_off)

        // 隐藏输入区域
        tvHint.visibility = View.GONE
        etPhoneOrEmail.visibility = View.GONE
        etVerificationCode.visibility = View.GONE
        etNewPassword.visibility = View.GONE
        etConfirmPassword.visibility = View.GONE
        btnSendCode.visibility = View.GONE
        tvVerificationCodeDisplay.visibility = View.GONE
        btnRecover.visibility = View.GONE
    }

    private fun showPasswordResetSuccess(username: String, password: String) {
        resultContainer.visibility = View.VISIBLE
        tvRecoveredUsername.text = username
        // 初始隐藏密码，显示密文
        tvRecoveredPassword.tag = password
        tvRecoveredPassword.text = "********"
        isPasswordVisible = false
        ivPasswordToggle.setImageResource(R.drawable.ic_visibility_off)

        // 隐藏输入区域
        tvHint.visibility = View.GONE
        etPhoneOrEmail.visibility = View.GONE
        etVerificationCode.visibility = View.GONE
        etNewPassword.visibility = View.GONE
        etConfirmPassword.visibility = View.GONE
        btnSendCode.visibility = View.GONE
        tvVerificationCodeDisplay.visibility = View.GONE
        btnRecover.visibility = View.GONE

        // 修改返回登录按钮文字
        btnGoLogin.text = "前往登录"
    }

    private fun togglePasswordVisibility() {
        isPasswordVisible = !isPasswordVisible
        if (isPasswordVisible) {
            tvRecoveredPassword.text = tvRecoveredPassword.tag?.toString() ?: tvRecoveredPassword.text.toString()
            if (tvRecoveredPassword.text != "********") {
                tvRecoveredPassword.tag = tvRecoveredPassword.text.toString()
            }
            ivPasswordToggle.setImageResource(R.drawable.ic_visibility)
        } else {
            tvRecoveredPassword.tag = tvRecoveredPassword.text.toString()
            tvRecoveredPassword.text = "********"
            ivPasswordToggle.setImageResource(R.drawable.ic_visibility_off)
        }
    }

    private fun generateSimulatedVerificationCode(): String {
        return Random.nextInt(1000, 9999).toString()
    }

    private fun showVerificationCode(code: String) {
        Log.d("AccountRecovery", "showVerificationCode called with: $code")
        tvVerificationCodeDisplay.apply {
            text = "验证码: $code"
            visibility = View.VISIBLE
        }
    }

    private fun startCountdown() {
        btnSendCode.isEnabled = false
        var countdown = 60

        val handler = Handler(Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                if (countdown > 0) {
                    btnSendCode.text = "${countdown}秒后重发"
                    countdown--
                    handler.postDelayed(this, 1000)
                } else {
                    btnSendCode.text = "获取验证码"
                    btnSendCode.isEnabled = true
                    resetVerificationState()
                }
            }
        }
        handler.post(runnable)
    }

    private fun resetVerificationState() {
        tvVerificationCodeDisplay.visibility = View.GONE
    }
}
