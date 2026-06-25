package com.tiktok.android_app.adapter

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.UserCoupon

/**
 * 优惠券选择适配器
 */
class CouponSelectAdapter(
    private var coupons: List<UserCoupon> = emptyList(),
    private var selectedCouponId: Long? = null,
    private var recommendedCouponId: Long? = null,
    private var orderAmount: Double = 0.0
) : RecyclerView.Adapter<CouponSelectAdapter.ViewHolder>() {

    private var onCouponSelectedListener: ((UserCoupon?) -> Unit)? = null
    private var onCouponDeselectedListener: (() -> Unit)? = null

    fun setOnCouponSelectedListener(listener: (UserCoupon?) -> Unit) {
        onCouponSelectedListener = listener
    }

    fun setOnCouponDeselectedListener(listener: () -> Unit) {
        onCouponDeselectedListener = listener
    }

    fun updateData(newCoupons: List<UserCoupon>, newSelectedId: Long?, newRecommendedId: Long?) {
        // 排序：推荐优惠券优先显示在最顶部，其次按减免金额从大到小排序，不可用的排在最后
        val sortedCoupons = newCoupons
            .sortedWith(compareByDescending<UserCoupon> { it.id == newRecommendedId }
                .thenByDescending { if (it.isUsable) it.discountValue else -1.0 })
        coupons = sortedCoupons
        selectedCouponId = newSelectedId
        recommendedCouponId = newRecommendedId
        notifyDataSetChanged()
    }

    fun getSelectedCoupon(): UserCoupon? {
        return coupons.find { it.id == selectedCouponId }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_coupon_select, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(coupons[position])
    }

    override fun getItemCount(): Int = coupons.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val leftSection: LinearLayout = itemView.findViewById(R.id.leftSection)
        private val tvDiscountAmount: TextView = itemView.findViewById(R.id.tvDiscountAmount)
        private val tvDiscountType: TextView = itemView.findViewById(R.id.tvDiscountType)
        private val tvCouponName: TextView = itemView.findViewById(R.id.tvCouponName)
        private val tvThreshold: TextView = itemView.findViewById(R.id.tvThreshold)
        private val tvMaxDiscount: TextView = itemView.findViewById(R.id.tvMaxDiscount)
        private val tvExpireDate: TextView = itemView.findViewById(R.id.tvExpireDate)
        private val ivSelected: ImageView = itemView.findViewById(R.id.ivSelected)
        private val tvRecommendTag: TextView = itemView.findViewById(R.id.tvRecommendTag)
        private val couponCard: LinearLayout = itemView.findViewById(R.id.couponCard)

        fun bind(coupon: UserCoupon) {
            // 设置优惠金额
            if (coupon.couponType == "FULL_REDUCE") {
                tvDiscountAmount.text = "¥${coupon.discountValue.toInt()}"
            } else {
                tvDiscountAmount.text = "${coupon.discountValue * 10}折"
            }

            // 设置优惠类型
            tvDiscountType.text = when (coupon.couponType) {
                "FULL_REDUCE" -> "满减券"
                "DISCOUNT" -> "折扣券"
                else -> coupon.couponType
            }

            // 设置优惠券名称
            tvCouponName.text = coupon.couponName

            // 设置门槛和最大折扣金额（同一行，不同颜色）
            val thresholdText = coupon.getThresholdText()
            val maxDiscountText = coupon.getMaxDiscountText()
            if (maxDiscountText != null) {
                // 折扣券：合并两个文本，设置不同颜色
                val spannable = SpannableString("$thresholdText $maxDiscountText")
                // "最高抵*元"部分设置为红色
                val redColor = Color.parseColor("#FF4757")
                spannable.setSpan(
                    ForegroundColorSpan(redColor),
                    thresholdText.length + 1,
                    thresholdText.length + 1 + maxDiscountText.length,
                    SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                tvThreshold.text = spannable
                tvMaxDiscount.visibility = View.GONE
            } else {
                // 非折扣券：只显示门槛文本
                tvThreshold.text = thresholdText
                tvThreshold.setTextColor(0xFF666666.toInt())
                tvMaxDiscount.visibility = View.GONE
            }

            // 设置有效期
            tvExpireDate.text = if (coupon.isPermanent) {
                "永久有效"
            } else if (coupon.expireAt.isNullOrBlank()) {
                "有效期至：--"
            } else {
                "有效期至：${formatDate(coupon.expireAt)}"
            }

            // 判断是否可用
            val canUse = coupon.isUsable && coupon.thresholdAmount <= orderAmount
            val isRecommended = coupon.id == recommendedCouponId

            // 设置推荐标签和边框
            if (isRecommended && canUse) {
                tvRecommendTag.visibility = View.VISIBLE
                // 启动脉冲动画
                val pulseAnim = AnimationUtils.loadAnimation(itemView.context, R.anim.pulse_recommend)
                tvRecommendTag.startAnimation(pulseAnim)
                // 为推荐优惠券添加圆角边框（无外边距）
                val borderDrawable = GradientDrawable().apply {
                    setStroke(3, Color.parseColor("#FF4757")) // 红色边框
                    cornerRadius = 12f
                    setColor(Color.WHITE)
                }
                couponCard.background = borderDrawable
            } else {
                tvRecommendTag.visibility = View.GONE
                tvRecommendTag.clearAnimation()
                couponCard.setBackgroundResource(R.drawable.bg_coupon_selectable)
            }

            // 设置选择状态
            val isSelected = coupon.id == selectedCouponId
            if (isSelected) {
                ivSelected.setImageResource(R.drawable.checkbox_circle_checked)
                // 选中状态：添加红色边框，左侧和上下有圆角
                val density = itemView.context.resources.displayMetrics.density
                val selectedBorder = GradientDrawable().apply {
                    setStroke(2, Color.parseColor("#FF4757"))
                    cornerRadii = floatArrayOf(
                        12f * density, 12f * density,  // top-left
                        0f, 0f,                        // top-right
                        0f, 0f,                        // bottom-right
                        12f * density, 12f * density   // bottom-left
                    )
                    setColor(Color.WHITE)
                }
                couponCard.background = selectedBorder
            } else if (canUse) {
                ivSelected.setImageResource(R.drawable.checkbox_circle_unchecked)
                couponCard.setBackgroundResource(R.drawable.bg_coupon_selectable)
            } else {
                // 金额不足，显示还差多少
                val remaining = coupon.thresholdAmount - orderAmount
                ivSelected.setImageResource(R.drawable.checkbox_circle_unchecked)
                couponCard.alpha = 0.5f
                tvThreshold.text = "还差¥${String.format("%.0f", remaining)}可用"
                tvThreshold.setTextColor(0xFFFF4757.toInt())
            }

            // 点击选择
            itemView.setOnClickListener {
                if (canUse) {
                    val previousSelectedId = selectedCouponId
                    // 如果点击已选中的优惠券，则取消选择
                    if (previousSelectedId == coupon.id) {
                        selectedCouponId = null
                        onCouponDeselectedListener?.invoke()
                    } else {
                        selectedCouponId = coupon.id
                        onCouponSelectedListener?.invoke(coupon)
                    }
                    notifyDataSetChanged()
                }
            }
        }

        private fun formatDate(dateStr: String): String {
            return try {
                if (dateStr.contains("T")) {
                    dateStr.substringBefore("T").replace("-", ".")
                } else {
                    dateStr.replace("-", ".")
                }
            } catch (e: Exception) {
                dateStr
            }
        }
    }
}
