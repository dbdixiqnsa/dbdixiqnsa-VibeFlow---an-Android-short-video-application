package com.tiktok.android_app

import android.app.Dialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.random.Random

class SlideVerificationDialog(
    context: Context,
    private val onVerificationComplete: (String) -> Unit
) : Dialog(context, R.style.CustomDialog) {

    private lateinit var slideButton: ImageView
    private lateinit var slideTrack: View
    private lateinit var tvSlideHint: TextView
    private lateinit var tvSlideComplete: TextView

    private var isDragging = false
    private var startX = 0f
    private var currentX = 0f
    private var trackWidth = 0f
    private var buttonWidth = 44f
    private var verificationCompleted = false

    init {
        setupDialog()
    }

    private fun setupDialog() {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_slide_verification, null)
        setContentView(view)

        // 初始化视图
        slideButton = view.findViewById(R.id.slideButton)
        slideTrack = view.findViewById(R.id.slideTrack)
        tvSlideHint = view.findViewById(R.id.tvSlideHint)
        tvSlideComplete = view.findViewById(R.id.tvSlideComplete)

        // 动态计算轨道宽度和按钮宽度
        view.post {
            // slideTrack的宽度就是可滑动的轨道宽度
            trackWidth = slideTrack.width.toFloat()
            buttonWidth = slideButton.width.toFloat()

        }

        // 设置触摸监听器
        slideButton.setOnTouchListener { _, event ->
            handleTouch(event)
            true
        }

        // 设置对话框属性
        window?.setBackgroundDrawableResource(android.R.color.transparent)
        setCancelable(true) // 点击外部区域可取消（非模态）

        // 设置对话框宽度和位置（解决全屏显示问题）
        window?.let { win ->
            val widthPx = (320 * context.resources.displayMetrics.density).toInt()
            val params = win.attributes
            params.width = widthPx
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.CENTER
            win.attributes = params
        }
    }

    private fun handleTouch(event: MotionEvent) {
        if (verificationCompleted) return

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                isDragging = true
                startX = event.rawX
                currentX = slideButton.x
                // 添加按下效果
                slideButton.animate()
                    .scaleX(0.95f)
                    .scaleY(0.95f)
                    .setDuration(100)
                    .start()
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDragging && trackWidth > 0 && buttonWidth > 0) {
                    val deltaX = event.rawX - startX
                    val maxX = trackWidth - buttonWidth
                    val newX = (currentX + deltaX).coerceIn(0f, maxX)

                    slideButton.x = newX

                    // 更新提示文本透明度
                    val progress = newX / maxX
                    tvSlideHint.alpha = 1 - progress.coerceIn(0f, 1f)

                    // 检查是否完成验证（必须滑到轨道末端）
                    if (newX >= maxX - 1f && maxX > 0) { // 必须滑到距离末端1px以内
                        completeVerification()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging && !verificationCompleted && trackWidth > 0 && buttonWidth > 0) {
                    // 没有完成验证，返回到起始位置
                    slideButton.animate()
                        .x(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(300)
                        .setInterpolator(AccelerateDecelerateInterpolator())
                        .start()

                    tvSlideHint.animate()
                        .alpha(1f)
                        .setDuration(200)
                        .start()
                }

                slideButton.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(100)
                    .start()

                isDragging = false
            }
        }
    }

    private fun completeVerification() {
        verificationCompleted = true

        // 显示完成状态
        tvSlideComplete.visibility = View.VISIBLE
        tvSlideHint.visibility = View.GONE

        // 锁定滑动块位置
        slideButton.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(200)
            .start()

        // 生成验证码并立即回调
        val verificationCode = generateVerificationCode()

        // 短暂延迟后关闭对话框并回调
        Handler(Looper.getMainLooper()).postDelayed({
            android.util.Log.d("SlideVerification", "About to call onVerificationComplete with code: $verificationCode")
            onVerificationComplete(verificationCode)
            dismiss()
        }, 800)
    }

    private fun generateVerificationCode(): String {
        return Random.nextInt(1000, 9999).toString() // 生成4位验证码
    }

    fun showWithAnimation() {
        show()
        // 添加显示动画
        slideButton.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(200)
            .start()
    }
}
