package com.tiktok.android_app.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import com.tiktok.android_app.R

class AvatarHoleLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    // default minimum hole radius in pixels (adjustable)
    private val minHoleRadiusPx: Float = dpToPx(16f)
    // horizontal offset for hole (positive moves hole to the right)
    private val holeOffsetXPx: Float = dpToPx(6f)
    // vertical offset for hole (positive moves hole down)
    private val holeOffsetYPx: Float = dpToPx(6f)
    // small badge nudge to the right and down when drawn (visual only)
    private val badgeOffsetXPx: Float = dpToPx(6f)
    private val badgeOffsetYPx: Float = dpToPx(6f)

    init {
        // required to allow clearing pixels
        setWillNotDraw(false)
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }

    override fun dispatchDraw(canvas: Canvas) {
        // We want to draw all children except the badge, punch a transparent hole, then draw the badge on top
        val badge = findViewById<ImageView?>(R.id.profileAddBadge)
        // temporarily hide badge so super.dispatchDraw doesn't draw it
        val originalBadgeVisibility = badge?.visibility ?: View.GONE
        badge?.visibility = View.INVISIBLE

        val saveCount = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        // draw background and other children (except badge)
        super.dispatchDraw(canvas)

        // compute hole center (prefer actual badge position)
        var cx: Float = 0f
        var cy: Float = 0f
        if (badge != null && badge.width > 0 && badge.height > 0) {
            val badgeLeft = badge.left.toFloat()
            val badgeTop = badge.top.toFloat()
            cx = badgeLeft + badge.width / 2f
            cy = badgeTop + badge.height / 2f
        } else {
            val marginEndPx = dpToPx(6f)
            val badgeSizePx = dpToPx(28f)
            cx = width - marginEndPx - badgeSizePx / 2f
            cy = height - marginEndPx - badgeSizePx / 2f
        }

        // apply additional downward/rightward offsets so hole sits slightly lower and right of badge center
        cy += holeOffsetYPx
        cx += holeOffsetXPx

        // compute avatar center and radius to make hole tangent to avatar boundary
        val avatar = findViewById<View?>(R.id.profileAvatar)
        val avatarCx: Float
        val avatarCy: Float
        val avatarRadius: Float
        if (avatar != null && avatar.width > 0 && avatar.height > 0) {
            avatarCx = avatar.left + avatar.width / 2f
            avatarCy = avatar.top + avatar.height / 2f
            avatarRadius = Math.min(avatar.width, avatar.height) / 2f
        } else {
            // fallback: assume centered avatar with size 92dp
            avatarCx = width / 2f
            avatarCy = height / 2f
            avatarRadius = dpToPx(92f) / 2f
        }

        // desired hole radius such that it is tangent to avatar boundary:
        // distance(badgeCenter, avatarCenter) - avatarRadius
        val dx = cx - avatarCx
        val dy = cy - avatarCy
        val dist = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        var holeRadius = dist - avatarRadius
        if (holeRadius < minHoleRadiusPx) holeRadius = minHoleRadiusPx

        // punch transparent circle
        canvas.drawCircle(cx, cy, holeRadius, clearPaint)

        // restore layer so further drawing is composited
        canvas.restoreToCount(saveCount)

        // draw badge on top so it is not cleared by the hole
        if (badge != null) {
            // compute optional outward adjustment so badge leaves a gap to avatar boundary
            val desiredGapPx = dpToPx(4f)
            val badgeOuterR = badge.width / 2f
            var drawLeft = badge.left.toFloat()
            var drawTop = badge.top.toFloat()
                    if (avatar != null && avatar.width > 0 && avatar.height > 0) {
                val dxBadge = cx - avatarCx
                val dyBadge = cy - avatarCy
                val distBadge = Math.hypot(dxBadge.toDouble(), dyBadge.toDouble()).toFloat()
                val holeRadius = Math.max(minHoleRadiusPx, distBadge - avatarRadius)
                if (badgeOuterR + desiredGapPx > holeRadius) {
                    val needMove = (badgeOuterR + desiredGapPx) - holeRadius
                    val nx = if (distBadge > 0f) dxBadge / distBadge else 1f
                    val ny = if (distBadge > 0f) dyBadge / distBadge else 0f
                    drawLeft += nx * needMove
                    drawTop += ny * needMove
                }
            }
                    // apply small visual nudge so badge sits a bit lower and to the right
                    drawLeft += badgeOffsetXPx
                    drawTop += badgeOffsetYPx
            canvas.save()
            canvas.translate(drawLeft, drawTop)
            badge.draw(canvas)
            canvas.restore()
            // restore original visibility
            badge.visibility = originalBadgeVisibility
        }
    }

    private fun dpToPx(dp: Float): Float {
        return dp * resources.displayMetrics.density
    }
}


