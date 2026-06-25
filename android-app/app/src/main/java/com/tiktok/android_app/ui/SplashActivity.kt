package com.tiktok.android_app.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tiktok.android_app.MainActivity
import com.tiktok.android_app.R

class SplashActivity : AppCompatActivity() {
    
    private lateinit var ivTiktokLogo: View
    private lateinit var textContainer: View
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 设置全屏
        setupFullScreen()
        
        setContentView(R.layout.splash_screen)
        
        // 初始化视图
        initViews()
        
        // 开始动画
        startSplashAnimation()
    }
    
    private fun setupFullScreen() {
        // 检查是否为华为手机
        val manufacturer = android.os.Build.MANUFACTURER.lowercase()

        if (manufacturer.contains("huawei") || manufacturer.contains("honor")) {
            // 华为手机特殊处理：使用传统方法确保状态栏完全隐藏
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN)

            // 设置状态栏和导航栏为透明
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT

            // 确保内容不延伸到系统栏区域
            WindowCompat.setDecorFitsSystemWindows(window, false)
        } else {
            // 其他手机：使用现代API隐藏状态栏
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

            // 设置状态栏透明
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }
    }
    
    private fun initViews() {
        ivTiktokLogo = findViewById(R.id.iv_tiktok_logo)
        textContainer = findViewById(R.id.text_container)
    }
    
    private fun startSplashAnimation() {
        // 创建动画集合
        val animatorSet = AnimatorSet()
        
        // 图标淡入动画
        val logoFadeIn = ObjectAnimator.ofFloat(ivTiktokLogo, "alpha", 0f, 1f)
        logoFadeIn.duration = 800
        
        // 图标缩放动画
        val logoScaleX = ObjectAnimator.ofFloat(ivTiktokLogo, "scaleX", 0.5f, 1f)
        val logoScaleY = ObjectAnimator.ofFloat(ivTiktokLogo, "scaleY", 0.5f, 1f)
        logoScaleX.duration = 800
        logoScaleY.duration = 800
        
        // 文字淡入动画
        val textFadeIn = ObjectAnimator.ofFloat(textContainer, "alpha", 0f, 1f)
        textFadeIn.duration = 600
        textFadeIn.startDelay = 400
        
        // 文字向上移动动画
        val textTranslateY = ObjectAnimator.ofFloat(textContainer, "translationY", 50f, 0f)
        textTranslateY.duration = 600
        textTranslateY.startDelay = 400
        
        // 组合动画
        animatorSet.playTogether(logoFadeIn, logoScaleX, logoScaleY, textFadeIn, textTranslateY)
        
        // 开始动画
        animatorSet.start()
        
        // 延迟跳转到主界面
        Handler(Looper.getMainLooper()).postDelayed({
            val intent = Intent(this, MainActivity::class.java)
            startActivity(intent)
            finish()
        }, 2000) // 2秒后跳转
    }
}
