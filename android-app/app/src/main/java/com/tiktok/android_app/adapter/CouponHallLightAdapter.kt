package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.Coupon

/**
 * 优惠券大厅适配器（浅色主题）
 */
class CouponHallLightAdapter(
    private val onClaimClick: (Coupon) -> Unit
) : RecyclerView.Adapter<CouponHallLightAdapter.ViewHolder>() {

    private var coupons: List<Coupon> = emptyList()

    fun updateData(newCoupons: List<Coupon>) {
        coupons = newCoupons
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_coupon_hall_light, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(coupons[position])
    }

    override fun getItemCount(): Int = coupons.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val leftSection: LinearLayout = itemView.findViewById(R.id.leftSection)
        private val tvDiscountAmount: TextView = itemView.findViewById(R.id.tvDiscountAmount)
        private val tvDiscountDesc: TextView = itemView.findViewById(R.id.tvDiscountDesc)
        private val tvCouponName: TextView = itemView.findViewById(R.id.tvCouponName)
        private val tvCouponType: TextView = itemView.findViewById(R.id.tvCouponType)
        private val tvThreshold: TextView = itemView.findViewById(R.id.tvThreshold)
        private val tvValidTime: TextView = itemView.findViewById(R.id.tvValidTime)
        private val tvRemainingCount: TextView = itemView.findViewById(R.id.tvRemainingCount)
        private val btnClaim: TextView = itemView.findViewById(R.id.btnClaim)
        private val tvClaimed: TextView = itemView.findViewById(R.id.tvClaimed)
        private val tvSoldOut: TextView = itemView.findViewById(R.id.tvSoldOut)

        fun bind(coupon: Coupon) {
            // 折扣金额/折扣率
            val amountText = if (coupon.type == "DISCOUNT") {
                String.format("%.1f折", coupon.discountValue)
            } else {
                String.format("¥%.0f", coupon.discountValue)
            }
            tvDiscountAmount.text = amountText

            // 描述
            tvDiscountDesc.text = if (coupon.type == "DISCOUNT") "折扣券" else "满减券"

            // 名称
            tvCouponName.text = coupon.name

            // 类型标签
            tvCouponType.text = if (coupon.type == "DISCOUNT") "折扣券" else "满减券"

            // 使用门槛
            if (coupon.thresholdAmount > 0) {
                tvThreshold.text = String.format("满%.0f元可用", coupon.thresholdAmount)
                tvThreshold.visibility = View.VISIBLE
            } else {
                tvThreshold.visibility = View.GONE
            }

            // 有效期
            val timeText = if (coupon.isPermanent) {
                "永久有效"
            } else {
                val endDate = coupon.endTime?.take(10)?.replace("-", ".") ?: "无期限"
                "有效期至 $endDate"
            }
            tvValidTime.text = timeText

            // 剩余数量
            val remaining = coupon.remainingCount ?: 0
            tvRemainingCount.text = String.format("剩余 %d 件", remaining)

            // 按钮状态
            when {
                !coupon.canClaim || remaining <= 0 -> {
                    // 已领取或已抢光
                    btnClaim.visibility = View.GONE
                    tvClaimed.visibility = if (!coupon.canClaim && remaining > 0) View.VISIBLE else View.GONE
                    tvSoldOut.visibility = if (remaining <= 0) View.VISIBLE else View.GONE
                }
                else -> {
                    btnClaim.visibility = View.VISIBLE
                    tvClaimed.visibility = View.GONE
                    tvSoldOut.visibility = View.GONE

                    btnClaim.setOnClickListener {
                        onClaimClick(coupon)
                    }
                }
            }
        }
    }
}
