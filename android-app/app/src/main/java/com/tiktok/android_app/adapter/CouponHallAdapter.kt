package com.tiktok.android_app.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.Coupon

/**
 * 优惠券大厅适配器
 */
class CouponHallAdapter(
    private var coupons: List<Coupon> = emptyList(),
    private val onClaimClick: ((Coupon) -> Unit)? = null
) : RecyclerView.Adapter<CouponHallAdapter.CouponHallViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CouponHallViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_coupon_hall, parent, false)
        return CouponHallViewHolder(view)
    }

    override fun onBindViewHolder(holder: CouponHallViewHolder, position: Int) {
        holder.bind(coupons[position])
    }

    override fun getItemCount(): Int = coupons.size

    fun updateData(newCoupons: List<Coupon>) {
        coupons = newCoupons
        notifyDataSetChanged()
    }

    fun getCurrentData(): List<Coupon> = coupons

    inner class CouponHallViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvDiscountAmount: TextView = itemView.findViewById(R.id.tvDiscountAmount)
        private val tvDiscountDesc: TextView = itemView.findViewById(R.id.tvDiscountDesc)
        private val tvCouponName: TextView = itemView.findViewById(R.id.tvCouponName)
        private val tvCouponType: TextView = itemView.findViewById(R.id.tvCouponType)
        private val tvThreshold: TextView = itemView.findViewById(R.id.tvThreshold)
        private val tvMaxDiscount: TextView = itemView.findViewById(R.id.tvMaxDiscount)
        private val tvValidTime: TextView = itemView.findViewById(R.id.tvValidTime)
        private val tvRemainingCount: TextView = itemView.findViewById(R.id.tvRemainingCount)
        private val btnClaim: TextView = itemView.findViewById(R.id.btnClaim)
        private val tvClaimed: TextView = itemView.findViewById(R.id.tvClaimed)
        private val tvSoldOut: TextView = itemView.findViewById(R.id.tvSoldOut)

        fun bind(coupon: Coupon) {
            // 设置优惠金额
            if (coupon.isFullReduce()) {
                tvDiscountAmount.text = "¥${coupon.discountValue.toInt()}"
                tvDiscountDesc.text = "满减券"
            } else {
                tvDiscountAmount.text = "${coupon.discountValue * 10}折"
                tvDiscountDesc.text = "折扣券"
            }

            // 设置优惠券名称
            tvCouponName.text = coupon.name

            // 设置类型标签
            tvCouponType.text = when (coupon.type) {
                "FULL_REDUCE" -> "满减券"
                "DISCOUNT" -> "折扣券"
                else -> coupon.type
            }

            // 设置门槛描述
            tvThreshold.text = coupon.getThresholdText()

            // 设置最大折扣金额（仅折扣券且有上限时显示）
            val maxDiscountText = coupon.getMaxDiscountText()
            if (maxDiscountText != null) {
                tvMaxDiscount.text = maxDiscountText
                tvMaxDiscount.visibility = View.VISIBLE
            } else {
                tvMaxDiscount.visibility = View.GONE
            }

            // 设置有效期
            tvValidTime.text = if (coupon.isPermanent) {
                "有效期：永久有效"
            } else {
                "有效期至：${formatDate(coupon.endTime ?: "")}"
            }

            // 设置剩余数量
            val remaining = coupon.remainingCount ?: (coupon.totalCount?.minus(coupon.claimedCount))
            if (remaining != null && remaining > 0) {
                tvRemainingCount.text = "剩余 $remaining 件"
            } else {
                tvRemainingCount.text = "库存充足"
            }

            // 设置领取按钮状态
            val isSoldOut = remaining != null && remaining <= 0
            when {
                !coupon.canClaim -> {
                    // 已领取
                    btnClaim.visibility = View.GONE
                    tvClaimed.visibility = View.VISIBLE
                    tvSoldOut.visibility = View.GONE
                }
                isSoldOut -> {
                    // 已抢光
                    btnClaim.visibility = View.GONE
                    tvClaimed.visibility = View.GONE
                    tvSoldOut.visibility = View.VISIBLE
                }
                else -> {
                    // 可领取
                    btnClaim.visibility = View.VISIBLE
                    tvClaimed.visibility = View.GONE
                    tvSoldOut.visibility = View.GONE
                }
            }

            // 领取按钮点击
            btnClaim.setOnClickListener {
                if (coupon.canClaim && !isSoldOut) {
                    onClaimClick?.invoke(coupon)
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
