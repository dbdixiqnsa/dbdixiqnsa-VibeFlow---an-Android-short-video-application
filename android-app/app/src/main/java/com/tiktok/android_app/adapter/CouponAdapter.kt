package com.tiktok.android_app.adapter

import android.graphics.Color
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.UserCoupon

/**
 * 优惠券列表适配器
 */
class CouponAdapter(
    private var coupons: List<UserCoupon> = emptyList(),
    private val onItemClick: ((UserCoupon) -> Unit)? = null
) : RecyclerView.Adapter<CouponAdapter.CouponViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CouponViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_coupon, parent, false)
        return CouponViewHolder(view)
    }

    override fun onBindViewHolder(holder: CouponViewHolder, position: Int) {
        holder.bind(coupons[position])
    }

    override fun getItemCount(): Int = coupons.size

    fun updateData(newCoupons: List<UserCoupon>) {
        coupons = newCoupons
        notifyDataSetChanged()
    }

    inner class CouponViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvDiscountAmount: TextView = itemView.findViewById(R.id.tvDiscountAmount)
        private val tvDiscountType: TextView = itemView.findViewById(R.id.tvDiscountType)
        private val tvCouponName: TextView = itemView.findViewById(R.id.tvCouponName)
        private val tvFrozenTag: TextView = itemView.findViewById(R.id.tvFrozenTag)
        private val tvThreshold: TextView = itemView.findViewById(R.id.tvThreshold)
        private val tvSeparator: TextView = itemView.findViewById(R.id.tvSeparator)
        private val tvMaxDiscount: TextView = itemView.findViewById(R.id.tvMaxDiscount)
        private val tvExpireDate: TextView = itemView.findViewById(R.id.tvExpireDate)
        private val tvStatus: TextView = itemView.findViewById(R.id.tvStatus)
        private val overlayStatus: FrameLayout = itemView.findViewById(R.id.overlayStatus)
        private val tvOverlayText: TextView = itemView.findViewById(R.id.tvOverlayText)
        private val leftSection: LinearLayout = itemView.findViewById(R.id.leftSection)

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

            // 设置门槛和最大折扣（同一行显示）
            val maxDiscountText = coupon.getMaxDiscountText()
            if (maxDiscountText != null) {
                tvThreshold.text = coupon.getThresholdText()
                tvSeparator.visibility = View.VISIBLE
                tvMaxDiscount.text = maxDiscountText
                tvMaxDiscount.visibility = View.VISIBLE
            } else {
                tvThreshold.text = coupon.getThresholdText()
                tvSeparator.visibility = View.GONE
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

            // 设置状态样式
            when (coupon.status) {
                "UNUSED" -> {
                    tvStatus.visibility = View.GONE
                    overlayStatus.visibility = View.GONE
                    itemView.alpha = 1.0f
                    leftSection.setBackgroundColor(Color.parseColor("#FF4757"))
                    tvDiscountAmount.setTextColor(Color.WHITE)
                    tvDiscountType.setTextColor(Color.WHITE)
                }
                "FROZEN" -> {
                    tvFrozenTag.visibility = View.VISIBLE
                    tvFrozenTag.text = "已冻结"
                    tvFrozenTag.setTextColor(Color.parseColor("#FF9500"))
                    tvStatus.visibility = View.GONE
                    overlayStatus.visibility = View.GONE
                    itemView.alpha = 0.85f
                    leftSection.setBackgroundColor(Color.parseColor("#FF9500"))
                    tvDiscountAmount.setTextColor(Color.WHITE)
                    tvDiscountType.setTextColor(Color.WHITE)

                    // 点击冻结标签显示提示气泡
                    tvFrozenTag.setOnClickListener { view ->
                        showFrozenTip(view)
                    }
                }
                "USED" -> {
                    tvStatus.visibility = View.GONE
                    overlayStatus.visibility = View.VISIBLE
                    tvOverlayText.text = "已使用"
                    itemView.alpha = 0.6f
                    leftSection.setBackgroundColor(Color.parseColor("#CCCCCC"))
                    tvDiscountAmount.setTextColor(Color.WHITE)
                    tvDiscountType.setTextColor(Color.WHITE)
                }
                "EXPIRED" -> {
                    tvStatus.visibility = View.GONE
                    overlayStatus.visibility = View.VISIBLE
                    tvOverlayText.text = "已过期"
                    itemView.alpha = 0.6f
                    leftSection.setBackgroundColor(Color.parseColor("#CCCCCC"))
                    tvDiscountAmount.setTextColor(Color.WHITE)
                    tvDiscountType.setTextColor(Color.WHITE)
                }
                else -> {
                    tvStatus.visibility = View.GONE
                    overlayStatus.visibility = View.GONE
                    itemView.alpha = 1.0f
                    leftSection.setBackgroundColor(Color.parseColor("#FF4757"))
                }
            }

            // 点击事件
            itemView.setOnClickListener {
                onItemClick?.invoke(coupon)
            }
        }

        private fun dpToPx(dp: Int): Int {
            return (dp * itemView.context.resources.displayMetrics.density).toInt()
        }

        private fun formatDate(dateStr: String): String {
            return try {
                if (dateStr.contains("T")) {
                    dateStr.substringBefore("T")
                } else {
                    dateStr
                }
            } catch (e: Exception) {
                dateStr
            }
        }

        private fun showFrozenTip(anchorView: View) {
            // 创建气泡视图
            val tipView = TextView(itemView.context).apply {
                text = "当前优惠券在某待支付订单中使用\n取消订单或订单自动过期后返还优惠卷"
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(dpToPx(12), dpToPx(8), dpToPx(12), dpToPx(8))
                gravity = Gravity.CENTER
            }

            // 创建PopupWindow
            val popup = PopupWindow(
                tipView,
                dpToPx(240),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                true
            ).apply {
                setBackgroundDrawable(null)
                elevation = 8f
                isOutsideTouchable = true
            }

            // 设置气泡背景
            val backgroundDrawable = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(8).toFloat()
                setColor(Color.parseColor("#CC333333"))
            }
            tipView.background = backgroundDrawable

            // 在标签下方显示
            popup.showAsDropDown(anchorView, dpToPx(-60), dpToPx(8))

            // 点击气泡外部自动关闭
            tipView.setOnClickListener {
                popup.dismiss()
            }
        }
    }
}
