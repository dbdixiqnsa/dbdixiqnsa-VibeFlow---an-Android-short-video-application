package com.tiktok.android_app.widget

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

/**
 * 自定义扫描线 View：结合垂直线性渐变（用于拖尾亮度）与水平径向渐变（用于中间宽两边窄的拖尾形状）。
 * 使用 ComposeShader 将两个 shader 相乘以得到期望的半椭圆拖尾效果。
 */
class ScanLineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 垂直渐变颜色（从上到下）
    private val startColor = Color.parseColor("#CCFFFFFF")
    private val centerColor = Color.parseColor("#88FFFFFF")
    private val endColor = Color.parseColor("#00FFFFFF")

    private var linearShader: LinearGradient? = null
    private var radialShader: RadialGradient? = null
    private var composeShader: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        // 垂直线性渐变：现在让底部为最亮，顶部透明（拖尾位于视图上方）
        linearShader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(endColor, centerColor, startColor),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        // 水平径向渐变：将径向渐变中心放到底部中心，使中间宽、两侧窄，且亮度集中在视图底部
        val radius = (w / 2f) * 1.0f
        radialShader = RadialGradient(
            w / 2f, h.toFloat(), radius,
            intArrayOf(Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        // 组合两个 shader：先使用垂直渐变，再用径向渐变作为 mask（DST_IN）
        try {
            composeShader = ComposeShader(linearShader!!, radialShader!!, PorterDuff.Mode.DST_IN)
        } catch (e: Exception) {
            // 某些硬件/SDK 组合上 ComposeShader + Xfermode 会抛异常，降级为只使用 linearShader
            composeShader = linearShader
        }

        paint.shader = composeShader
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // 绘制一个圆角矩形（使边缘更柔和）
        val rectF = RectF(0f, 0f, width.toFloat(), height.toFloat())
        val radius = height / 2f
        canvas.drawRoundRect(rectF, radius, radius, paint)
    }
}

