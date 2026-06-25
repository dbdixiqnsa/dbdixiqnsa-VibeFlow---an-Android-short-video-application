package com.tiktok.android_app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.graphics.Color
import android.widget.LinearLayout
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import android.app.Activity
import android.app.Dialog
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.widget.ImageButton
import android.widget.TextView
import android.graphics.LinearGradient
import android.graphics.Shader
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.ClickableSpan
import android.text.method.LinkMovementMethod
import android.graphics.Color as AndroidColor
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.lifecycleScope
import com.google.gson.Gson
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.ShopApiService
import com.tiktok.android_app.network.ShopApplication
import com.tiktok.android_app.network.ApplicationDetailResponse
import com.tiktok.android_app.network.ResubmitApplicationRequest
import com.bumptech.glide.Glide
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.utils.UnifiedToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * 开店申请页面（使用 XML 布局，重构以匹配设计稿）
 */
class ShopApplicationActivity : AppCompatActivity() {

    private val REQUEST_CODE_PICK_FILE = 5001
    private val REQUEST_CODE_SUBMIT = 5002
    private var lastUploadedUrl: String? = null
    private var merchantType: String = "INDIVIDUAL" // 默认个人
    private lateinit var checkboxAgree: CheckBox
    private var currentApplicationId: Long = 0 // 当前申请ID

    // 按钮引用
    private lateinit var btnSubmit: Button
    private lateinit var btnModifyApplication: Button
    private lateinit var tvEnterCompanySmall: TextView
    private lateinit var tvEnterSoleSmall: TextView
    private lateinit var tvEnterIndividualSmall: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 让内容延伸到状态栏，实现透明状态栏的沉浸式效果
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        // 使用布局文件
        setContentView(R.layout.activity_shop_application)

        // 绑定视图
        val ivBanner = findViewById<ImageView>(R.id.iv_banner)
        val btnBack = findViewById<ImageButton>(R.id.btn_back)
        val tvTitle = findViewById<TextView>(R.id.tv_title)

        // 设置返回按钮点击事件
        btnBack.setOnClickListener { finish() }

        // 将状态栏设置为黑色图标（深色图标），适配白色/亮色背景
        try {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            // true => 显示深色状态栏图标（黑色）
            controller.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        // 为标题设置横向渐变文字（黑 -> 紫 -> 黑）
        try {
            val tvTitle = findViewById<TextView>(R.id.tv_banner_title)
            // 在视图布局完成后再应用 shader，确保宽度已计算
            tvTitle.post {
                try {
                    val titleText = tvTitle.text.toString()
                    val textWidth = tvTitle.paint.measureText(titleText)
                    val shader = LinearGradient(
                        0f, 0f, textWidth, 0f,
                        intArrayOf(Color.parseColor("#000000"), Color.parseColor("#6A3AB8"), Color.parseColor("#000000")),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    tvTitle.paint.shader = shader
                    tvTitle.invalidate()
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        // 标题栏和banner文字内容的定位已通过布局文件直接设置

        // 加载用户入驻申请进度
        loadApplicationProgress()

        // 设置刷新按钮点击事件
        val btnRefreshProgress = findViewById<ImageButton>(R.id.btn_refresh_progress)
        btnRefreshProgress.setOnClickListener {
            // 检查按钮是否已经在加载中
            if (btnRefreshProgress.isEnabled == false) return@setOnClickListener

            // 禁用按钮，防止重复点击
            btnRefreshProgress.isEnabled = false
            // 改变按钮颜色为蓝色
            btnRefreshProgress.setColorFilter(android.graphics.Color.parseColor("#007BFF"))

            // 开始旋转动画
            val rotateAnimation = android.view.animation.RotateAnimation(
                0f, 360f,
                android.view.animation.Animation.RELATIVE_TO_SELF, 0.5f,
                android.view.animation.Animation.RELATIVE_TO_SELF, 0.5f
            ).apply {
                duration = 600 // 减少duration让旋转更快
                repeatCount = android.view.animation.Animation.INFINITE
                interpolator = android.view.animation.LinearInterpolator()
            }
            btnRefreshProgress.startAnimation(rotateAnimation)

            loadApplicationProgress()
        }

        val btnCompany = findViewById<View>(R.id.btn_enter_company)
        val btnSole = findViewById<View>(R.id.btn_enter_sole)
        val btnIndividual = findViewById<View>(R.id.btn_enter_individual)
        checkboxAgree = findViewById<CheckBox>(R.id.checkbox_agree)
        btnSubmit = findViewById<Button>(R.id.btn_submit)
        btnModifyApplication = findViewById<Button>(R.id.btn_modify_application)

        // 选择入驻身份，改变样式以示选中（简单方式）
        fun clearSelection() {
            btnCompany.alpha = 1.0f
            btnSole.alpha = 1.0f
            btnIndividual.alpha = 1.0f
        }

        btnCompany.setOnClickListener {
            clearSelection()
            merchantType = "COMPANY"
            btnCompany.alpha = 0.7f
        }
        btnSole.setOnClickListener {
            clearSelection()
            merchantType = "SOLE_PROPRIETOR"
            btnSole.alpha = 0.7f
        }
        btnIndividual.setOnClickListener {
            clearSelection()
            merchantType = "INDIVIDUAL"
            btnIndividual.alpha = 0.7f
        }
        // 小"立即入驻"按钮单独跳转：点击时直接进入提交表单并带上对应 merchantType
        tvEnterCompanySmall = findViewById<TextView>(R.id.tv_enter_company_small)
        tvEnterSoleSmall = findViewById<TextView>(R.id.tv_enter_sole_small)
        tvEnterIndividualSmall = findViewById<TextView>(R.id.tv_enter_individual_small)

        tvEnterCompanySmall.setOnClickListener {
            // 检查协议勾选
            if (!checkboxAgree.isChecked) {
                showAgreementDialog("COMPANY")
                return@setOnClickListener
            }
            // 跳转到提交页，自动填充为企业类型
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            intent.putExtra("merchantType", "COMPANY")
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }
        tvEnterSoleSmall.setOnClickListener {
            // 检查协议勾选
            if (!checkboxAgree.isChecked) {
                showAgreementDialog("SOLE_PROPRIETOR")
                return@setOnClickListener
            }
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            intent.putExtra("merchantType", "SOLE_PROPRIETOR")
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }
        tvEnterIndividualSmall.setOnClickListener {
            // 检查协议勾选
            if (!checkboxAgree.isChecked) {
                showAgreementDialog("INDIVIDUAL")
                return@setOnClickListener
            }
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            intent.putExtra("merchantType", "INDIVIDUAL")
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }

        // 底部“大入口”按钮：直接进入提交页面，但不带 merchantType（用户需选择）
        btnSubmit.setOnClickListener {
            if (!checkboxAgree.isChecked) {
                // 使用与登录一致的自定义弹窗样式（dialog_login_agreement.xml）
                val inflater = LayoutInflater.from(this)
                val dialogView = inflater.inflate(R.layout.dialog_login_agreement, null)
                val dialog = Dialog(this)
                dialog.setContentView(dialogView)

                // 更新文案为“同意并入驻”
                val tvTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
                val tvSubtitle = dialogView.findViewById<TextView>(R.id.tvDialogSubtitle)
                val btnAgree = dialogView.findViewById<Button>(R.id.btnDialogAgree)
                val tvDisagree = dialogView.findViewById<TextView>(R.id.tvDialogDisagree)

                tvTitle.text = "确认入驻"
                tvSubtitle.text = "您尚未勾选用户协议，是否同意并入驻？"
                btnAgree.text = "同意并入驻"

                btnAgree.setOnClickListener {
                    checkboxAgree.isChecked = true
                    dialog.dismiss()
                    val userId = getCurrentUserId()
                    if (userId == null || userId <= 0) {
                        UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                        return@setOnClickListener
                    }
                    val intent = Intent(this, ShopSubmissionActivity::class.java)
                    intent.putExtra("userId", userId)
                    startActivityForResult(intent, REQUEST_CODE_SUBMIT)
                }

                tvDisagree.setOnClickListener {
                    dialog.dismiss()
                }

                // 可选：禁用 dialog 以外区域点击关闭（保持与登录弹窗行为一致）
                dialog.setCanceledOnTouchOutside(true)
                dialog.show()
                return@setOnClickListener
            }
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            // 不传 merchantType，让用户在提交页选择或保持空
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }
    }

    /**
     * 获取当前用户ID
     */
    private fun getCurrentUserId(): Long? {
        return try {
            val token = getAuthToken()
            android.util.Log.d("ShopApplicationActivity", "Auth token present: ${token.isNotEmpty()}, length: ${token.length}")

            if (token.isNotEmpty()) {
                val userId = JwtUtils.getUserIdFromToken(token)
                android.util.Log.d("ShopApplicationActivity", "Parsed user ID from token: $userId")
                userId.takeIf { it > 0 }
            } else {
                android.util.Log.w("ShopApplicationActivity", "No auth token found")
                null
            }
        } catch (e: Exception) {
            android.util.Log.e("ShopApplicationActivity", "Failed to get current user ID", e)
            null
        }
    }

    /**
     * 获取认证Token
     */
    private fun getAuthToken(): String {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            prefs.getString("user_token", "") ?: ""
        } catch (e: Exception) {
            android.util.Log.e("ShopApplicationActivity", "Error getting auth token", e)
            ""
        }
    }

    /**
     * 显示协议勾选提示对话框
     */
    private fun showAgreementDialog(merchantType: String) {
        val inflater = LayoutInflater.from(this)
        val dialogView = inflater.inflate(R.layout.dialog_login_agreement, null)
        val dialog = Dialog(this)
        dialog.setContentView(dialogView)

        // 更新文案为"同意并入驻"
        val tvTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
        val tvSubtitle = dialogView.findViewById<TextView>(R.id.tvDialogSubtitle)
        val btnAgree = dialogView.findViewById<Button>(R.id.btnDialogAgree)
        val tvDisagree = dialogView.findViewById<TextView>(R.id.tvDialogDisagree)

        tvTitle.text = "确认入驻"
        tvSubtitle.text = "您尚未勾选用户协议，是否同意并入驻？"
        btnAgree.text = "同意并入驻"

        btnAgree.setOnClickListener {
            checkboxAgree.isChecked = true
            dialog.dismiss()

            // 执行入驻逻辑
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            intent.putExtra("merchantType", merchantType)
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }

        tvDisagree.setOnClickListener {
            dialog.dismiss()
        }

        // 可选：禁用 dialog 以外区域点击关闭（保持与登录弹窗行为一致）
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
    }

    /**
     * 加载用户入驻申请进度
     */
    private fun loadApplicationProgress() {
        val userId = getCurrentUserId()
        if (userId == null || userId <= 0) {
            // 用户未登录，不显示进度面板
            return
        }

        lifecycleScope.launch {
            try {
                val api = ApiClient.createService(ShopApiService::class.java)
                val response = api.getUserApplications(userId)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body() != null && response.body()!!.code == 200) {
                        val applications = response.body()!!.data ?: emptyList()
                        updateProgressUI(applications)
                    } else {
                        // API调用失败，隐藏进度面板
                        findViewById<LinearLayout>(R.id.progress_check_panel).visibility = View.GONE
                    }

                    // 延迟1.5秒后停止动画，确保动画至少持续1.5秒
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        val btnRefreshProgress = findViewById<ImageButton>(R.id.btn_refresh_progress)
                        btnRefreshProgress.clearAnimation()
                        btnRefreshProgress.setColorFilter(android.graphics.Color.parseColor("#666666"))
                        btnRefreshProgress.isEnabled = true
                    }, 1500)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    // 网络异常，隐藏进度面板
                    findViewById<LinearLayout>(R.id.progress_check_panel).visibility = View.GONE

                    // 延迟1.5秒后停止动画，确保动画至少持续1.5秒
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        val btnRefreshProgress = findViewById<ImageButton>(R.id.btn_refresh_progress)
                        btnRefreshProgress.clearAnimation()
                        btnRefreshProgress.setColorFilter(android.graphics.Color.parseColor("#666666"))
                        btnRefreshProgress.isEnabled = true
                    }, 1500)
                }
            }
        }
    }

    /**
     * 根据申请列表更新进度UI
     */
    private fun updateProgressUI(applications: List<ShopApplication>) {
        val progressPanel = findViewById<LinearLayout>(R.id.progress_check_panel)
        val noApplicationLayout = findViewById<LinearLayout>(R.id.no_application_layout)
        val progressLayout = findViewById<LinearLayout>(R.id.progress_layout)
        val rejectionLayout = findViewById<LinearLayout>(R.id.rejection_layout)
        val tvProgressStatus = findViewById<TextView>(R.id.tv_progress_status)
        val tvProgressDetail = findViewById<TextView>(R.id.tv_progress_detail)
        val tvRejectionReason = findViewById<TextView>(R.id.tv_rejection_reason)

        // 按钮引用已在类级别声明

        if (applications.isEmpty()) {
            // 没有申请记录，恢复按钮为正常状态
            progressPanel.visibility = View.VISIBLE
            noApplicationLayout.visibility = View.VISIBLE
            progressLayout.visibility = View.GONE

            // 恢复按钮为初始状态
            restoreButtonsToInitialState(btnSubmit, tvEnterCompanySmall, tvEnterSoleSmall, tvEnterIndividualSmall)

            return
        }

        // 获取最新的申请（按创建时间倒序，取第一个）
        val latestApplication = applications.maxByOrNull { it.id }

        if (latestApplication == null) {
            progressPanel.visibility = View.GONE
            return
        }

        // 存储当前申请ID
        currentApplicationId = latestApplication.id

        progressPanel.visibility = View.VISIBLE
        noApplicationLayout.visibility = View.GONE
        progressLayout.visibility = View.VISIBLE

        when (latestApplication.status) {
            "SUBMITTED" -> {
                tvProgressStatus.text = "已提交申请"
                tvProgressDetail.text = "您的入驻申请已提交，平台正在审核中，请耐心等待"
                rejectionLayout.visibility = View.GONE

                // 禁用所有入驻按钮
                updateButtonsToPendingState(btnSubmit, tvEnterCompanySmall, tvEnterSoleSmall, tvEnterIndividualSmall)
            }
            "PLATFORM_REVIEW" -> {
                tvProgressStatus.text = "平台审核中"
                tvProgressDetail.text = "平台正在对您的资质材料进行审核，预计1-3个工作日完成"
                rejectionLayout.visibility = View.GONE

                // 禁用所有入驻按钮
                updateButtonsToPendingState(btnSubmit, tvEnterCompanySmall, tvEnterSoleSmall, tvEnterIndividualSmall)
            }
            "ACCOUNT_VERIFICATION" -> {
                tvProgressStatus.text = "账户验证中"
                tvProgressDetail.text = "审核通过，正在进行账户验证，预计1-3个工作日完成"
                rejectionLayout.visibility = View.GONE

                // 禁用所有入驻按钮
                updateButtonsToPendingState(btnSubmit, tvEnterCompanySmall, tvEnterSoleSmall, tvEnterIndividualSmall)
            }
            "APPROVED" -> {
                tvProgressStatus.text = "入驻成功"
                // 给域名添加蓝色样式和点击事件
                val domainText = "YOUR_SERVER_IP:3001"
                val fullText = "恭喜！您的入驻申请已通过审核，请使用电脑浏览器访问$domainText"
                val spannableString = SpannableString(fullText)
                val domainStart = fullText.indexOf(domainText)
                val domainEnd = domainStart + domainText.length
                spannableString.setSpan(
                    ForegroundColorSpan(AndroidColor.parseColor("#007AFF")),
                    domainStart,
                    domainEnd,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                // 设置点击事件：复制域名
                spannableString.setSpan(object : android.text.style.ClickableSpan() {
                    override fun onClick(widget: View) {
                        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = android.content.ClipData.newPlainText("domain", domainText)
                        clipboard.setPrimaryClip(clip)
                        showCopySuccessToast()
                    }
                }, domainStart, domainEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                tvProgressDetail.text = spannableString
                tvProgressDetail.movementMethod = LinkMovementMethod.getInstance()
                rejectionLayout.visibility = View.GONE

                // 恢复按钮状态（已入驻成功，不需要再入驻）
                updateButtonsToDisabledState(btnSubmit, tvEnterCompanySmall, tvEnterSoleSmall, tvEnterIndividualSmall)
            }
            "REJECTED" -> {
                tvProgressStatus.text = "申请未通过"
                tvProgressDetail.text = "很抱歉，您的入驻申请未能通过审核"
                rejectionLayout.visibility = View.VISIBLE
                tvRejectionReason.text = latestApplication.rejectionReason ?: "暂无详细原因说明，请联系客服了解更多信息"

                // 显示修改申请资料按钮（仅在拒绝状态显示）
                btnModifyApplication.visibility = View.VISIBLE
                btnModifyApplication.setOnClickListener {
                    modifyApplication()
                }

                // 设置为重新申请状态
                btnSubmit.isEnabled = true
                btnSubmit.text = "重新申请入驻"
                // 设置底部按钮点击事件为重新申请
                btnSubmit.setOnClickListener {
                    resubmitApplication()
                }

                tvEnterCompanySmall.text = "重新入驻"
                tvEnterSoleSmall.text = "重新入驻"
                tvEnterIndividualSmall.text = "重新入驻"
                tvEnterCompanySmall.isClickable = true
                tvEnterSoleSmall.isClickable = true
                tvEnterIndividualSmall.isClickable = true

                // 设置三个按钮的点击事件为重新申请
                tvEnterCompanySmall.setOnClickListener {
                    resubmitApplication()
                }
                tvEnterSoleSmall.setOnClickListener {
                    resubmitApplication()
                }
                tvEnterIndividualSmall.setOnClickListener {
                    resubmitApplication()
                }
            }
            else -> {
                tvProgressStatus.text = "状态未知"
                tvProgressDetail.text = "您的申请状态暂时无法确认，请联系客服获取帮助"
                rejectionLayout.visibility = View.GONE

                // 未知状态下禁用按钮
                updateButtonsToPendingState(btnSubmit, tvEnterCompanySmall, tvEnterSoleSmall, tvEnterIndividualSmall)
            }
        }
    }

    /**
     * 将所有入驻按钮设置为等待审核状态
     */
    private fun updateButtonsToPendingState(btnSubmit: Button, tvCompany: TextView, tvSole: TextView, tvIndividual: TextView) {
        btnSubmit.isEnabled = false
        btnSubmit.text = "等待审核"
        // 隐藏修改按钮
        btnModifyApplication.visibility = View.GONE

        tvCompany.text = "等待审核"
        tvCompany.isClickable = false

        tvSole.text = "等待审核"
        tvSole.isClickable = false

        tvIndividual.text = "等待审核"
        tvIndividual.isClickable = false
    }

    /**
     * 将所有入驻按钮设置为已完成状态（不可用）
     */
    private fun updateButtonsToDisabledState(btnSubmit: Button, tvCompany: TextView, tvSole: TextView, tvIndividual: TextView) {
        btnSubmit.isEnabled = false
        btnSubmit.text = "已入驻"
        // 隐藏修改按钮
        btnModifyApplication.visibility = View.GONE

        tvCompany.text = "已入驻"
        tvCompany.isClickable = false

        tvSole.text = "已入驻"
        tvSole.isClickable = false

        tvIndividual.text = "已入驻"
        tvIndividual.isClickable = false
    }

    /**
     * 恢复所有入驻按钮为初始状态（可点击，跳转到提交页面）
     */
    private fun restoreButtonsToInitialState(btnSubmit: Button, tvCompany: TextView, tvSole: TextView, tvIndividual: TextView) {
        btnSubmit.isEnabled = true
        btnSubmit.text = "立即0元入驻"
        // 隐藏修改按钮
        btnModifyApplication.visibility = View.GONE
        // 恢复底部按钮的默认点击事件
        btnSubmit.setOnClickListener {
            if (!checkboxAgree.isChecked) {
                val inflater = LayoutInflater.from(this)
                val dialogView = inflater.inflate(R.layout.dialog_login_agreement, null)
                val dialog = Dialog(this)
                dialog.setContentView(dialogView)

                val tvTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
                val tvSubtitle = dialogView.findViewById<TextView>(R.id.tvDialogSubtitle)
                val btnAgree = dialogView.findViewById<Button>(R.id.btnDialogAgree)
                val tvDisagree = dialogView.findViewById<TextView>(R.id.tvDialogDisagree)

                tvTitle.text = "确认入驻"
                tvSubtitle.text = "您尚未勾选用户协议，是否同意并入驻？"
                btnAgree.text = "同意并入驻"

                btnAgree.setOnClickListener {
                    checkboxAgree.isChecked = true
                    dialog.dismiss()
                    val userId = getCurrentUserId()
                    if (userId == null || userId <= 0) {
                        UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                        return@setOnClickListener
                    }
                    val intent = Intent(this, ShopSubmissionActivity::class.java)
                    intent.putExtra("userId", userId)
                    startActivityForResult(intent, REQUEST_CODE_SUBMIT)
                }

                tvDisagree.setOnClickListener {
                    dialog.dismiss()
                }

                dialog.setCanceledOnTouchOutside(true)
                dialog.show()
                return@setOnClickListener
            }
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }

        tvCompany.text = "立即入驻"
        tvCompany.isClickable = true

        tvSole.text = "立即入驻"
        tvSole.isClickable = true

        tvIndividual.text = "立即入驻"
        tvIndividual.isClickable = true

        // 恢复三个按钮的默认点击事件
        tvEnterCompanySmall.setOnClickListener {
            if (!checkboxAgree.isChecked) {
                showAgreementDialog("COMPANY")
                return@setOnClickListener
            }
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            intent.putExtra("merchantType", "COMPANY")
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }

        tvEnterSoleSmall.setOnClickListener {
            if (!checkboxAgree.isChecked) {
                showAgreementDialog("SOLE_PROPRIETOR")
                return@setOnClickListener
            }
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            intent.putExtra("merchantType", "SOLE_PROPRIETOR")
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }

        tvEnterIndividualSmall.setOnClickListener {
            if (!checkboxAgree.isChecked) {
                showAgreementDialog("INDIVIDUAL")
                return@setOnClickListener
            }
            val userId = getCurrentUserId()
            if (userId == null || userId <= 0) {
                UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            val intent = Intent(this, ShopSubmissionActivity::class.java)
            intent.putExtra("merchantType", "INDIVIDUAL")
            intent.putExtra("userId", userId)
            startActivityForResult(intent, REQUEST_CODE_SUBMIT)
        }
    }


    /**
     * 重新提交申请
     */
    private fun resubmitApplication() {
        val userId = getCurrentUserId()
        if (userId == null || userId <= 0) {
            UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (currentApplicationId <= 0) {
            UnifiedToast.showErrorCenter(this, "申请信息缺失", ColorTheme.DARK_TRANSPARENT)
            return
        }

        lifecycleScope.launch {
            try {
                val api = ApiClient.createService(ShopApiService::class.java)
                val request = ResubmitApplicationRequest(userId = userId)
                val response = api.resubmitApplication(currentApplicationId, request)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body() != null && response.body()!!.code == 200) {
                        UnifiedToast.showSuccessCenter(this@ShopApplicationActivity, "重新申请提交成功", ColorTheme.DARK_TRANSPARENT)
                        // 重新加载进度
                        loadApplicationProgress()
                    } else {
                        val message = response.body()?.message ?: "重新申请失败"
                        UnifiedToast.showErrorCenter(this@ShopApplicationActivity, message, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showErrorCenter(this@ShopApplicationActivity, "重新申请异常：${e.message}", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 修改申请资料（加载已有数据并跳转到编辑页面）
     */
    private fun modifyApplication() {
        val userId = getCurrentUserId()
        if (userId == null || userId <= 0) {
            UnifiedToast.showErrorCenter(this, "用户信息缺失，请重新登录", ColorTheme.DARK_TRANSPARENT)
            return
        }

        if (currentApplicationId <= 0) {
            UnifiedToast.showErrorCenter(this, "申请信息缺失", ColorTheme.DARK_TRANSPARENT)
            return
        }

        lifecycleScope.launch {
            try {
                val api = ApiClient.createService(ShopApiService::class.java)
                // 先获取申请详情（含文档列表）
                val detailResponse = api.getApplicationDetailAlt(currentApplicationId)

                withContext(Dispatchers.Main) {
                    if (detailResponse.isSuccessful && detailResponse.body() != null && detailResponse.body()!!.code == 200) {
                        val body = detailResponse.body()!!.data
                        if (body != null) {
                            val appData = body["application"] as? Map<String, Any?>
                            val docsData = body["documents"] as? List<Map<String, Any?>> ?: emptyList()

                            if (appData != null) {
                                // 将申请数据转为 Intent 传递到编辑页面
                                val intent = Intent(this@ShopApplicationActivity, ShopSubmissionActivity::class.java)
                                intent.putExtra("userId", userId)
                                intent.putExtra("applicationId", currentApplicationId)
                                intent.putExtra("merchantType", appData["merchantType"] as? String ?: "INDIVIDUAL")
                                intent.putExtra("storeName", appData["storeName"] as? String ?: "")
                                intent.putExtra("contactName", appData["contactName"] as? String ?: "")
                                intent.putExtra("contactPhone", appData["contactPhone"] as? String ?: "")
                                intent.putExtra("contactEmail", appData["contactEmail"] as? String ?: "")
                                intent.putExtra("businessLicenseNo", appData["businessLicenseNo"] as? String ?: "")
                                intent.putExtra("legalPersonId", appData["legalPersonId"] as? String ?: "")

                                // 传递文档列表（URL和docType）
                                val docUrls = docsData.mapNotNull { doc ->
                                    (doc["url"] as? String)?.let { url ->
                                        mapOf(
                                            "url" to (url),
                                            "docType" to (doc["docType"] as? String ?: "")
                                        )
                                    }
                                }
                                // 将文档列表序列化传递（使用JSON）
                                val gson = com.google.gson.Gson()
                                intent.putExtra("documentsJson", gson.toJson(docUrls))

                                startActivityForResult(intent, REQUEST_CODE_SUBMIT)
                            } else {
                                UnifiedToast.showErrorCenter(this@ShopApplicationActivity, "加载申请数据失败", ColorTheme.DARK_TRANSPARENT)
                            }
                        } else {
                            UnifiedToast.showErrorCenter(this@ShopApplicationActivity, "加载申请数据失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        val message = detailResponse.body()?.message ?: "加载申请数据失败"
                        UnifiedToast.showErrorCenter(this@ShopApplicationActivity, message, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showErrorCenter(this@ShopApplicationActivity, "加载申请数据异常：${e.message}", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == REQUEST_CODE_SUBMIT && resultCode == Activity.RESULT_OK) {
            // 从提交页面成功返回，刷新进度状态
            loadApplicationProgress()
        }
    }

    /**
     * 显示复制成功提示（居中显示）
     */
    private fun showCopySuccessToast() {
        UnifiedToast.showSuccessCenter(this, "复制成功", ColorTheme.DARK_TRANSPARENT)
    }
}

