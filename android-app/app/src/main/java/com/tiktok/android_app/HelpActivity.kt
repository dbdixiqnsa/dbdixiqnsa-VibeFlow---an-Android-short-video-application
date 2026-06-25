package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat

/**
 * 简单的帮助页面（列表样式），可根据需要补充具体项和跳转
 */
class HelpActivity : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var btnAccountRecovery: LinearLayout
    private lateinit var btnDeviceInfo: LinearLayout
    private lateinit var btnFaq1: LinearLayout
    private lateinit var btnFaq2: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_help)

        // 设置状态栏图标为深色（黑色），以配合白色背景的帮助页面
        try {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = true
        } catch (e: Exception) {
            // ignore
        }
        // 设置状态栏背景颜色为浅灰（rgb(245,245,245)）
        try {
            window.statusBarColor = ContextCompat.getColor(this, R.color.light_gray)
        } catch (_: Exception) {}

        btnBack = findViewById(R.id.btnHelpBack)
        btnBack.setOnClickListener {
            finish()
        }

        btnAccountRecovery = findViewById(R.id.btnAccountRecovery)
        btnAccountRecovery.setOnClickListener {
            val intent = Intent(this, AccountRecoveryActivity::class.java)
            startActivity(intent)
        }

        btnDeviceInfo = findViewById(R.id.btnDeviceInfo)
        btnDeviceInfo.setOnClickListener {
            val intent = Intent(this, DeviceInfoActivity::class.java)
            startActivity(intent)
        }

        // 常见问题点击事件
        btnFaq1 = findViewById(R.id.btnFaq1)
        btnFaq1.setOnClickListener {
            val intent = Intent(this, FAQDetailActivity::class.java)
            intent.putExtra(FAQDetailActivity.EXTRA_FAQ_ID, 1)
            intent.putExtra(FAQDetailActivity.EXTRA_FAQ_TITLE, "手机号已注销如何登录账号？")
            startActivity(intent)
        }

        btnFaq2 = findViewById(R.id.btnFaq2)
        btnFaq2.setOnClickListener {
            val intent = Intent(this, FAQDetailActivity::class.java)
            intent.putExtra(FAQDetailActivity.EXTRA_FAQ_ID, 2)
            intent.putExtra(FAQDetailActivity.EXTRA_FAQ_TITLE, "为什么登录时需要进行「安全验证」？")
            startActivity(intent)
        }
    }
}


