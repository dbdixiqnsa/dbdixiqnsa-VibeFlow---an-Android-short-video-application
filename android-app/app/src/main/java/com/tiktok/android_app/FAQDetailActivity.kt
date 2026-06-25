package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat

/**
 * FAQ详情页面 - 显示常见问题的详细解答
 */
class FAQDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_FAQ_ID = "extra_faq_id"
        const val EXTRA_FAQ_TITLE = "extra_faq_title"
        const val CUSTOMER_SERVICE_PHONE = "15017941558"

        // FAQ数据模型
        data class FAQItem(
            val id: Int,
            val title: String,
            val answer: String,
            val steps: List<String>? = null,
            val tips: String? = null
        )

        // 预设的常见问题数据
        val faqList = listOf(
            FAQItem(
                id = 1,
                title = "手机号已注销如何登录账号？",
                answer = "如果您的手机号已经注销无法接收验证码，可以通过以下方式进行账号找回：\n\n1. 使用邮箱账号登录\n2. 通过第三方平台（微信/QQ/Apple）授权登录\n3. 通过账号ID或昵称搜索登录\n4. 联系客服提交身份信息找回",
                steps = listOf(
                    "一、打开登录页面",
                    "二、选择「帮助」入口",
                    "三、选择找回方式（手机验证/邮箱验证）",
                    "四、按照提示完成身份验证",
                    "五、验证成功后设置新密码即可登录"
                ),
                tips = "建议您尽快绑定邮箱或第三方账号，以便在手机号无法使用时仍能登录账号。"
            ),
            FAQItem(
                id = 2,
                title = "为什么登录时需要进行「安全验证」？",
                answer = "安全验证是保护您账号安全的重要措施，主要原因包括：\n\n1. 防止账号被盗 - 验证可以阻止恶意程序自动尝试登录\n2. 保护个人信息 - 确保是您本人在操作\n3. 遵守法规要求 - 按照网络安全法等法规要求进行身份验证\n4. 异常登录检测 - 当系统检测到异地或异常登录时会加强验证",
                tips = "如果您频繁遇到安全验证，建议检查网络环境是否安全，并定期更换账号密码。"
            ),
            FAQItem(
                id = 3,
                title = "如何修改账号绑定的手机号？",
                answer = "您可以通过以下步骤修改绑定的手机号：\n\n1. 进入「我的」-「设置」-「账号与安全」\n2. 点击「手机号」\n3. 选择「更换手机号」\n4. 输入原手机号验证码和新手机号\n5. 完成新手机号验证即可",
                tips = "每个账号仅支持绑定一个手机号，更换后原手机号将自动解绑。"
            ),
            FAQItem(
                id = 4,
                title = "账号密码忘记了怎么办？",
                answer = "如果忘记了账号密码，可以通过以下方式重置：\n\n1. 在登录页面点击「忘记密码」\n2. 选择验证方式（手机验证码/邮箱/身份信息）\n3. 完成身份验证\n4. 设置新的登录密码\n\n注意：重置密码后，您需要使用新密码登录账号。",
                tips = "建议设置包含字母、数字和特殊符号的复杂密码，以提高账号安全性。"
            ),
            FAQItem(
                id = 5,
                title = "如何联系人工客服？",
                answer = "您可以通过以下方式联系人工客服：\n\n1. App内联系：\n   - 进入「我的」-「设置」-「帮助与反馈」\n   - 点击「联系客服」\n\n2. 电话联系：\n   - 拨打客服热线：400-xxx-xxxx\n   - 服务时间：周一至周日 9:00-21:00\n\n3. 邮件联系：\n   - 发送邮件至 support@example.com",
                tips = "为快速解决您的问题，请准备好您的账号信息和具体问题描述。"
            ),
            FAQItem(
                id = 6,
                title = "账号被封禁如何解封？",
                answer = "如果您的账号被封禁，可以尝试以下方法解封：\n\n1. 查看封禁通知了解封禁原因\n2. 进入「帮助与反馈」-「账号解封」\n3. 提交解封申请，说明具体情况\n4. 等待客服审核处理\n\n注意：严重违规可能导致永久封禁，请遵守平台规则。",
                tips = "请认真阅读社区规则，避免再次违规。解封申请通常在1-3个工作日内处理完成。"
            )
        )
    }

    private lateinit var btnBack: ImageView
    private lateinit var tvFaqTitle: TextView
    private lateinit var tvQuestionTitle: TextView
    private lateinit var tvAnswerContent: TextView
    private lateinit var layoutSteps: LinearLayout
    private lateinit var layoutStepsContent: LinearLayout
    private lateinit var layoutTips: LinearLayout
    private lateinit var tvTipsContent: TextView
    private lateinit var btnContactSupport: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_faq_detail)

        // 设置状态栏
        setupStatusBar()

        // 初始化视图
        initViews()

        // 加载数据
        loadFAQData()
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

    private fun initViews() {
        btnBack = findViewById(R.id.btnFaqBack)
        tvFaqTitle = findViewById(R.id.tvFaqTitle)
        tvQuestionTitle = findViewById(R.id.tvQuestionTitle)
        tvAnswerContent = findViewById(R.id.tvAnswerContent)
        layoutSteps = findViewById(R.id.layoutSteps)
        layoutStepsContent = findViewById(R.id.layoutStepsContent)
        layoutTips = findViewById(R.id.layoutTips)
        tvTipsContent = findViewById(R.id.tvTipsContent)
        btnContactSupport = findViewById(R.id.btnContactSupport)

        // 返回按钮点击事件
        btnBack.setOnClickListener {
            finish()
        }

        // 联系客服点击事件 - 拨打电话
        btnContactSupport.setOnClickListener {
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = android.net.Uri.parse("tel:$CUSTOMER_SERVICE_PHONE")
            }
            startActivity(intent)
        }
    }

    private fun loadFAQData() {
        val faqId = intent.getIntExtra(EXTRA_FAQ_ID, -1)
        val faqTitle = intent.getStringExtra(EXTRA_FAQ_TITLE) ?: ""

        // 设置顶部标题
        tvFaqTitle.text = "常见问题"

        // 查找对应的FAQ数据
        val faqItem = faqList.find { it.id == faqId }

        if (faqItem != null) {
            // 设置问题标题
            tvQuestionTitle.text = faqItem.title
            tvAnswerContent.text = faqItem.answer

            // 显示解决办法步骤
            if (!faqItem.steps.isNullOrEmpty()) {
                layoutSteps.visibility = View.VISIBLE
                layoutStepsContent.removeAllViews()

                faqItem.steps.forEachIndexed { index, step ->
                    val stepView = createStepView(index + 1, step)
                    layoutStepsContent.addView(stepView)
                }
            } else {
                layoutSteps.visibility = View.GONE
            }

            // 显示温馨提示
            if (!faqItem.tips.isNullOrEmpty()) {
                layoutTips.visibility = View.VISIBLE
                tvTipsContent.text = faqItem.tips
            } else {
                layoutTips.visibility = View.GONE
            }
        } else {
            // 如果没有找到数据，显示默认内容
            tvQuestionTitle.text = faqTitle
            tvAnswerContent.text = "抱歉，暂无详细信息。请联系客服获取帮助。"
            layoutSteps.visibility = View.GONE
            layoutTips.visibility = View.GONE
        }
    }

    private fun createStepView(stepNumber: Int, stepContent: String): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 12
            }
        }

        // 步骤编号圆形背景
        val numberBg = android.view.View(this).apply {
            layoutParams = LinearLayout.LayoutParams(24.dpToPx(), 24.dpToPx()).apply {
                marginEnd = 12
            }
            setBackgroundResource(R.drawable.bg_faq_step_number)
        }

        // 步骤编号文字
        val numberText = TextView(this).apply {
            text = stepNumber.toString()
            setTextColor(ContextCompat.getColor(this@FAQDetailActivity, R.color.white))
            textSize = 12f
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        // 将文字添加到圆形背景容器
        val numberContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(24.dpToPx(), 24.dpToPx()).apply {
                marginEnd = 12
            }
            addView(numberBg)
            addView(numberText)
            // 隐藏原始的圆形背景，用容器包裹实现居中
            numberBg.visibility = View.INVISIBLE
        }

        // 步骤内容文字
        val contentText = TextView(this).apply {
            text = stepContent
            setTextColor(ContextCompat.getColor(this@FAQDetailActivity, R.color.text_primary))
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        }

        container.addView(numberContainer)
        container.addView(contentText)

        return container
    }

    private fun Int.dpToPx(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }
}
