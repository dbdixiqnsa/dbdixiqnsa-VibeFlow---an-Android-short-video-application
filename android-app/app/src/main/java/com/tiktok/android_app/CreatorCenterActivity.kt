package com.tiktok.android_app

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

class CreatorCenterActivity : AppCompatActivity() {

    private lateinit var btnBack: LinearLayout
    private lateinit var starRing: ImageView
    private lateinit var centerStar: ImageView
    private lateinit var tvWelcomeTitle: TextView
    private lateinit var tvWelcomeSubtitle: TextView
    private lateinit var motivationContainer: LinearLayout
    private lateinit var publishContainer: LinearLayout
    private lateinit var btnPublish: Button
    private lateinit var cardPersistence: LinearLayout
    private lateinit var cardTrend: LinearLayout
    private lateinit var cardInteract: LinearLayout
    private lateinit var cardQuality: LinearLayout

    private lateinit var rotateAnimation: Animation
    private lateinit var pulseAnimation: Animation
    private lateinit var fadeInAnimation: Animation

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_creator_center)

        initViews()
        setupStatusBar()
        setupAnimations()
        setupClickListeners()
        startEnterAnimations()
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        starRing = findViewById(R.id.starRing)
        centerStar = findViewById(R.id.centerStar)
        tvWelcomeTitle = findViewById(R.id.tvWelcomeTitle)
        tvWelcomeSubtitle = findViewById(R.id.tvWelcomeSubtitle)
        motivationContainer = findViewById(R.id.motivationContainer)
        publishContainer = findViewById(R.id.publishContainer)
        btnPublish = findViewById(R.id.btnPublish)
        cardPersistence = findViewById(R.id.cardPersistence)
        cardTrend = findViewById(R.id.cardTrend)
        cardInteract = findViewById(R.id.cardInteract)
        cardQuality = findViewById(R.id.cardQuality)
    }

    private fun setupStatusBar() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = false
            window.statusBarColor = android.graphics.Color.TRANSPARENT
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun setupAnimations() {
        rotateAnimation = AnimationUtils.loadAnimation(this, R.anim.creator_star_rotate)
        pulseAnimation = AnimationUtils.loadAnimation(this, R.anim.creator_star_pulse)
        fadeInAnimation = AlphaAnimation(0f, 1f).apply {
            duration = 500
        }
    }

    private fun setupClickListeners() {
        btnBack.setOnClickListener {
            finish()
        }

        btnPublish.setOnClickListener {
            val intent = Intent(this, VideoUploadActivity::class.java)
            startActivity(intent)
        }

        // 卡片点击效果
        val cards = listOf(cardPersistence, cardTrend, cardInteract, cardQuality)
        cards.forEach { card ->
            card.setOnClickListener {
                val scaleDown = AnimationUtils.loadAnimation(this, R.anim.creator_card_click)
                it.startAnimation(scaleDown)
            }
        }
    }

    private fun startEnterAnimations() {
        // 启动外圈旋转动画
        starRing.startAnimation(rotateAnimation)

        // 中央星星放大出现
        centerStar.scaleX = 0f
        centerStar.scaleY = 0f
        centerStar.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(600)
            .setInterpolator(OvershootInterpolator(1.5f))
            .start()

        // 星星出现后开始脉动
        centerStar.postDelayed({
            centerStar.startAnimation(pulseAnimation)
        }, 800)

        // 标题淡入
        tvWelcomeTitle.alpha = 0f
        tvWelcomeTitle.animate()
            .alpha(1f)
            .setStartDelay(300)
            .setDuration(500)
            .start()

        // 副标题淡入
        tvWelcomeSubtitle.alpha = 0f
        tvWelcomeSubtitle.animate()
            .alpha(1f)
            .setStartDelay(500)
            .setDuration(500)
            .start()

        // 激励文案区域淡入
        motivationContainer.alpha = 0f
        motivationContainer.translationY = 50f
        motivationContainer.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(700)
            .setDuration(500)
            .start()

        // 激励卡片依次出现
        val cards = listOf(cardPersistence, cardTrend, cardInteract, cardQuality)
        cards.forEachIndexed { index, card ->
            card.alpha = 0f
            card.translationX = -100f
            card.animate()
                .alpha(1f)
                .translationX(0f)
                .setStartDelay((900 + index * 150).toLong())
                .setDuration(400)
                .start()
        }

        // 发布按钮弹入
        publishContainer.alpha = 0f
        publishContainer.scaleX = 0.8f
        publishContainer.scaleY = 0.8f
        publishContainer.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(1500)
            .setDuration(500)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()
    }

    override fun onDestroy() {
        super.onDestroy()
        starRing.clearAnimation()
        centerStar.clearAnimation()
    }
}
