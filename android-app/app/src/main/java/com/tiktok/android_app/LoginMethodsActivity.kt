package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class LoginMethodsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login_methods)

        // 设置状态栏图标为黑色
        window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        // 获取当前登录模式
        val currentMode = intent.getStringExtra("current_mode") ?: "PHONE"

        // 返回按钮
        val btnBackLoginMethods = findViewById<TextView>(R.id.btnBackLoginMethods)
        btnBackLoginMethods.setOnClickListener {
            finish()
        }

        // 根据当前模式隐藏相应的选项并设置点击事件
        val btnUsernamePasswordLogin = findViewById<TextView>(R.id.btnUsernamePasswordLogin)
        val btnPhoneCodeLogin = findViewById<TextView>(R.id.btnPhoneCodeLogin)
        val btnEmailLogin = findViewById<TextView>(R.id.btnEmailLogin)

        when (currentMode) {
            "PHONE" -> btnPhoneCodeLogin.visibility = android.view.View.GONE
            "USERNAME" -> btnUsernamePasswordLogin.visibility = android.view.View.GONE
            "EMAIL" -> btnEmailLogin.visibility = android.view.View.GONE
        }

        // 用户名密码登录
        btnUsernamePasswordLogin.setOnClickListener {
            val resultIntent = Intent().apply {
                putExtra("login_mode", "username")
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }

        // 手机号验证码登录
        btnPhoneCodeLogin.setOnClickListener {
            val resultIntent = Intent().apply {
                putExtra("login_mode", "phone")
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }

        // 邮箱登录
        btnEmailLogin.setOnClickListener {
            val resultIntent = Intent().apply {
                putExtra("login_mode", "email")
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }

        // 去注册
        val btnGoToRegister = findViewById<TextView>(R.id.btnGoToRegister)
        btnGoToRegister.setOnClickListener {
            val intent = Intent(this, RegisterActivity::class.java)
            startActivity(intent)
        }
    }
}
