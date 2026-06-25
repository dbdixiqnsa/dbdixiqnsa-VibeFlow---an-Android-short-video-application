package com.tiktok.android_app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat

/**
 * 右侧字母索引视图，绘制传入的 sections 并通过回调通知触摸到的索引
 * 注释使用中文。
 */
class SideIndexView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var sections: Array<String> = emptyArray()
    private var sectionPositions: IntArray = intArrayOf()
    private var paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.gray_light)
        textSize = resources.displayMetrics.scaledDensity * 12
        textAlign = Paint.Align.CENTER
    }

    private var listener: ((index: Int, section: String) -> Unit)? = null

    fun setOnSectionTouchListener(l: (Int, String) -> Unit) {
        listener = l
    }

    fun setSections(secs: Array<String>, positions: IntArray) {
        sections = secs
        sectionPositions = positions
        visibility = if (sections.isEmpty()) View.GONE else View.VISIBLE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (sections.isEmpty()) return
        // 计算文字高度与间距，限制字母表集中显示区域（居中、占比约 60% 高度或实际需要高度）
        val fm = paint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        val gap = textHeight * 0.12f
        val desiredTotal = sections.size * (textHeight + gap)
        val maxBlock = height.toFloat() * 0.6f
        val blockHeight = if (desiredTotal < maxBlock) desiredTotal else maxBlock
        val heightPer = blockHeight / sections.size
        val centerX = width / 2f
        val startTop = (height - blockHeight) / 2f
        for (i in sections.indices) {
            val centerY = startTop + heightPer * i + heightPer / 2f
            // baseline = centerY - (ascent+descent)/2
            val baseline = centerY - (fm.ascent + fm.descent) / 2f
            canvas.drawText(sections[i], centerX, baseline, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sections.isEmpty()) return false
        // 与绘制保持一致的集中区域映射：使用相同的计算来确定 block 范围
        val fm = paint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        val gap = textHeight * 0.12f
        val desiredTotal = sections.size * (textHeight + gap)
        val maxBlock = height.toFloat() * 0.6f
        val blockHeight = if (desiredTotal < maxBlock) desiredTotal else maxBlock
        val startTop = (height - blockHeight) / 2f
        val yRaw = event.y
        // 将触摸映射到集中区域索引，超出区域的触摸映射到最接近的索引
        val relativeY = (yRaw - startTop).coerceIn(0f, blockHeight)
        val index = ((relativeY / blockHeight) * sections.size).toInt().coerceIn(0, sections.size - 1)
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                listener?.invoke(index, sections[index])
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}


