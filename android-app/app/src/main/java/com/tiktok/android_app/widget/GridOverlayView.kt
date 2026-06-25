package com.tiktok.android_app.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * 简单的网格点覆盖，用于扫码页面的点阵背景
 * - 在 onDraw 中沿宽高绘制小圆点，间距由 dotSpacing 决定
 */
class GridOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val dotRadius = 1.6f * resources.displayMetrics.density
    // 增大间距以降低密度（原 24dp -> 36dp）
    private val dotSpacing = 36f * resources.displayMetrics.density
    // 渐变相关：中心处 alpha 最大，向上下两端逐渐变淡到 minAlpha
    private val maxAlpha = 140    // 中心点 alpha (0..255)
    private val minAlpha = 12     // 边缘最低 alpha

    // 注：注释使用中文（workspace 规则）

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        // 计算垂直渐变：以视图垂直中心为基准，距离越远点越淡
        val centerY = h / 2f
        val maxDist = centerY.coerceAtLeast(1f)

        var y = dotSpacing / 2f
        while (y < h) {
            // 计算当前行相对于中心的衰减因子（0..1）
            val dist = kotlin.math.abs(y - centerY)
            val factor = 1f - (dist / maxDist) // 1 在中心，接近 0 在边缘
            // 线性插值 alpha
            val alpha = (minAlpha + (maxAlpha - minAlpha) * factor).toInt().coerceIn(0, 255)
            dotPaint.alpha = alpha

            var x = dotSpacing / 2f
            while (x < w) {
                canvas.drawCircle(x, y, dotRadius, dotPaint)
                x += dotSpacing
            }
            y += dotSpacing
        }
    }
}

