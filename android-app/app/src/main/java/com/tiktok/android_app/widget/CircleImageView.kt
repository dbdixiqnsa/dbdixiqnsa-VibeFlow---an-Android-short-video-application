package com.tiktok.android_app.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView

/**
 * 圆形头像组件
 * 将图片裁剪为圆形显示
 */
class CircleImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {
    
    private val path = Path()
    private val rect = RectF()
    
    override fun onDraw(canvas: Canvas) {
        val width = width
        val height = height
        val radius = minOf(width, height) / 2f
        
        // 创建圆形路径
        path.reset()
        path.addCircle(width / 2f, height / 2f, radius, Path.Direction.CW)
        
        // 裁剪画布为圆形
        canvas.clipPath(path)
        
        // 绘制图片
        super.onDraw(canvas)
    }
}
