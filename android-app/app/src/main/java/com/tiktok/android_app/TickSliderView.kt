package com.tiktok.android_app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/** 简单的刻度滑动条，绘制刻度并处理单点拖动与吸附刻度逻辑。 */
class TickSliderView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.LTGRAY
        strokeWidth = 4f
    }
    private val majorTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.DKGRAY
        strokeWidth = 6f
    }
    private val indicatorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF6A00")
        strokeWidth = 8f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF6A00")
        textSize = 36f
        textAlign = Paint.Align.CENTER
    }

    private var minValue = 0f
    private var maxValue = 100f
    private var step = 1f
    private var currentValue = 0f
    // track offset in pixels: how much the tick track is shifted (positive -> moves right)
    private var trackOffset = 0f
    // 视觉密度：>1 时刻度会变稀疏（每个刻度间距变大），默认 1.0
    private var visualDensity = 1f

    private var onValueChanged: ((Float) -> Unit)? = null

    // touch
    private var activePointerId = -1
    private var displayMode = DisplayMode.PERCENT
    private var angleOffset = 0f

    enum class DisplayMode {
        PERCENT, ANGLE, VALUE
    }

    fun setRange(min: Float, max: Float, stepSize: Float) {
        minValue = min
        maxValue = max
        step = stepSize
        currentValue = minValue
        invalidate()
    }

    /**
     * 设置视觉密度：>1 表示刻度稀疏（间距更大），<1 表示更密集
     */
    fun setVisualDensity(multiplier: Float) {
        visualDensity = multiplier.coerceAtLeast(0.1f)
        invalidate()
    }

    fun setValue(value: Float) {
        currentValue = value.coerceIn(minValue, maxValue)
        invalidate()
    }

    fun setOnValueChanged(listener: (Float) -> Unit) {
        onValueChanged = listener
    }

    fun setDisplayMode(mode: DisplayMode, offset: Float = 0f) {
        displayMode = mode
        angleOffset = offset
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val left = paddingLeft + 24f
        val right = w - paddingRight - 24f
        val centerY = h / 2f

        // draw baseline
        canvas.drawLine(left, centerY, right, centerY, tickPaint)

        // draw ticks
        // compute steps and gap
        val totalStepsFloat = (maxValue - minValue) / step
        // effective total steps for visual drawing adjusted by visualDensity
        val effectiveTotalSteps = max(1, (totalStepsFloat / visualDensity).toInt())
        val gap = (right - left) / effectiveTotalSteps

        // draw ticks relative to trackOffset; center is fixed indicator
        val centerX = w / 2f
        // determine the x position for step i: x = left + i*gap + trackOffset
        for (i in 0..effectiveTotalSteps) {
            val x = left + i * gap + trackOffset
            // skip drawing ticks far outside view for performance
            if (x < left - 2 * gap || x > right + 2 * gap) continue
            val isMajor = (i % 5 == 0)
            val tickTop = if (isMajor) centerY - 20f else centerY - 12f
            val paint = if (isMajor) majorTickPaint else tickPaint
            canvas.drawLine(x, tickTop, x, centerY + 12f, paint)
        }

        // draw fixed center indicator
        canvas.drawLine(centerX, centerY - 36f, centerX, centerY + 36f, indicatorPaint)

        // compute currentValue based on center position and trackOffset
        // compute currentValue based on center position and trackOffset using effectiveTotalSteps mapping
        val ratio = ((centerX - trackOffset) - left) / (right - left)
        currentValue = (minValue + ratio * (maxValue - minValue)).coerceIn(minValue, maxValue)
        val text = when (displayMode) {
            DisplayMode.PERCENT -> String.format("%.0f%%", currentValue)
            DisplayMode.ANGLE -> {
                val angle = currentValue + angleOffset
                String.format("%.0f°", angle)
            }
            DisplayMode.VALUE -> String.format("%.0f", currentValue)
        }
        canvas.drawText(text, centerX, centerY - 50f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastTouchX = event.x
                parent.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx != -1) {
                    val x = event.getX(idx)
                    val dx = x - lastTouchX
                    lastTouchX = x
                    // move trackOffset by dx to match drag direction
                    trackOffset += dx
                    // clamp so value stays within range
                    clampTrackOffset()
                    onValueChanged?.invoke(currentValue)
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activePointerId = -1
                // 不进行吸附，释放后保持当前位置
                onValueChanged?.invoke(currentValue)
                parent.requestDisallowInterceptTouchEvent(false)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
    private var lastTouchX = 0f

    private fun clampTrackOffset() {
        val left = paddingLeft + 24f
        val right = width.toFloat() - paddingRight - 24f
        val centerX = width.toFloat() / 2f
        // compute ratio at center
        val ratio = ((centerX - trackOffset) - left) / (right - left)
        val value = (minValue + ratio * (maxValue - minValue))
        if (value < minValue) {
            trackOffset = centerX - left - 0f
        } else if (value > maxValue) {
            trackOffset = centerX - right
        }
    }

    private fun snapToStep() {
        // 已移除吸附逻辑，保留空实现以便兼容调用（当前无行为）
        onValueChanged?.invoke(currentValue)
        invalidate()
    }
}


