package com.tiktok.android_app.adapter

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.graphics.Paint
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.style.StrikethroughSpan
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.R
import com.tiktok.android_app.model.Order
import com.tiktok.android_app.model.OrderItem
import com.tiktok.android_app.model.OrderMerchant
import com.tiktok.android_app.model.OrderStatus
import com.tiktok.android_app.model.ShippingStatus
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import retrofit2.Call
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.TimeZone

/**
 * 订单列表适配器
 */
class OrderAdapter(
    private val orders: MutableList<Order>,
    private val onOrderClick: (Order) -> Unit,
    private val onPayClick: (Order) -> Unit,
    private val onConfirmClick: (Order) -> Unit,
    private val onDetailClick: (Order) -> Unit,
    private val onOrderExpired: (() -> Unit)? = null,
    private val api: MallApi? = null  // 用于调用后端 API
) : RecyclerView.Adapter<OrderAdapter.OrderVH>() {

    private val handler = Handler(Looper.getMainLooper())
    private val countdownMap = mutableMapOf<Long, Runnable>()
    private var lastExpiredOrderId: Long = -1

    companion object {
        private const val TAG = "OrderAdapter"
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrderVH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_order, parent, false)
        return OrderVH(v)
    }

    override fun getItemCount(): Int = orders.size

    override fun onBindViewHolder(holder: OrderVH, position: Int) {
        holder.bind(orders[position])
    }

    /**
     * 启动所有待支付订单的倒计时
     * 通过遍历可见的 ViewHolder 来启动倒计时
     */
    fun startCountdowns() {
        val recyclerView = (null as? android.view.View)?.let {
            // 无法直接获取 RecyclerView，跳过
        }
        // 由于无法直接访问 RecyclerView，这里不做操作
        // 倒计时将在 bind 方法中自动启动
    }

    /**
     * 停止所有倒计时
     */
    fun stopAllCountdowns() {
        countdownMap.values.forEach { handler.removeCallbacks(it) }
        countdownMap.clear()
    }

    /**
     * 为指定订单启动倒计时
     */
    private fun startCountdown(order: Order) {
        if (!order.shouldShowCountdown()) return
        // 倒计时由每个 ViewHolder 自己管理
    }

    fun updateOrders(newOrders: List<Order>) {
        orders.clear()
        orders.addAll(newOrders)
        notifyDataSetChanged()
    }

    fun addMoreOrders(newOrders: List<Order>) {
        val startPos = orders.size
        orders.addAll(newOrders)
        notifyItemRangeInserted(startPos, newOrders.size)
    }

    override fun onViewRecycled(holder: OrderVH) {
        super.onViewRecycled(holder)
        holder.stopCountdown()
    }

    inner class OrderVH(view: View) : RecyclerView.ViewHolder(view) {
        private val orderNumber: TextView = view.findViewById(R.id.orderNumber)
        private val status: TextView = view.findViewById(R.id.orderStatus)
        private val productContainer: LinearLayout = view.findViewById(R.id.orderProductContainer)
        private val totalPrice: TextView = view.findViewById(R.id.orderTotalPrice)
        private val itemCount: TextView = view.findViewById(R.id.orderItemCount)
        private val payBtn: TextView = view.findViewById(R.id.orderPayBtn)
        private val confirmBtn: TextView = view.findViewById(R.id.orderConfirmBtn)
        private val detailBtn: TextView = view.findViewById(R.id.orderDetailBtn)
        private val orderTime: TextView = view.findViewById(R.id.orderTime)
        private val orderCountdown: TextView = view.findViewById(R.id.orderCountdown)

        private var currentRunnable: Runnable? = null
        private var currentOrderId: Long = -1

        fun bind(order: Order) {
            // 先停止之前的倒计时
            stopCountdown()

            // 设置订单号
            orderNumber.text = "订单号：${order.orderNo ?: ""}"

            // 获取原始订单状态（用于判断过期和倒计时）
            val orderStatus = OrderStatus.fromValue(order.status)

            // 直接使用后端返回的订单状态
            // 后端在计算 displayStatus 时会考虑部分退款场景
            val displayStatus = order.status

            // 检查是否包含"退款全部被拒绝"提示
            val isAllRejected = displayStatus.contains("退款全部被拒绝")
            val baseStatus = if (isAllRejected) {
                // 提取基础状态（去掉"(退款全部被拒绝)"后缀）
                displayStatus.substringBefore("(退款全部被拒绝)").trim()
            } else {
                displayStatus
            }

            // 设置订单状态 - 根据商品综合计算状态
            // 统计各状态商品数量
            val items = order.items ?: emptyList()

            // 先按退款状态分类：非退款商品 vs 退款中/已退款商品
            val nonRefundItems = items.filter {
                it.refundStatus != "REFUNDED" &&
                it.refundStatus != "APPROVED" &&
                it.refundStatus !in listOf("PENDING", "REQUESTED", "PROCESSING", "AUTO_APPROVED")
            }
            val refundingItems = items.filter {
                it.refundStatus in listOf("PENDING", "REQUESTED", "PROCESSING", "AUTO_APPROVED")
            }
            val refundedItems = items.filter {
                it.refundStatus == "REFUNDED" || it.refundStatus == "APPROVED"
            }

            // 只统计非退款商品的发货状态
            var pendingCount = 0      // 待发货
            var shippedCount = 0      // 已发货
            var deliveredCount = 0    // 已送达
            var receivedCount = 0     // 已收货

            nonRefundItems.forEach { item ->
                when (item.shippingStatus) {
                    "RECEIVED" -> receivedCount++
                    "DELIVERED" -> deliveredCount++
                    "SHIPPED" -> shippedCount++
                    "PENDING", "PREPARING" -> pendingCount++
                }
            }

            val totalCount = items.size
            val nonRefundCount = nonRefundItems.size
            val activeCount = pendingCount + shippedCount + deliveredCount + receivedCount

            // 根据商品状态综合计算订单主状态和子提示
            val (statusText, statusColor) = when {
                // 待支付
                order.status == "PENDING" -> "待支付" to "#FFFF4444"
                // 已过期
                order.status == "EXPIRED" -> "已过期" to "#FF999999"
                // 已取消
                order.status == "CANCELLED" -> "已取消" to "#FF999999"
                // 全部已退款
                activeCount == 0 && refundedItems.size == totalCount -> "已退款" to "#FF4CAF50"
                // 有商品退款中 - 优先显示退款中
                refundingItems.isNotEmpty() -> {
                    val hint = if (totalCount > 1) "(含${refundingItems.size}件退款中)" else ""
                    "退款中" + hint to "#FFFF9800"
                }
                // 所有非退款商品都已收货 -> 已完成
                nonRefundCount > 0 && receivedCount == nonRefundCount -> {
                    val hint = if (totalCount > 1 && refundedItems.isNotEmpty()) "(含${refundedItems.size}件已退款)" else if (totalCount > 1) "($receivedCount/$totalCount)" else ""
                    "已完成" + hint to "#FF4CAF50"
                }
                // 部分已收货（非退款商品中部分已收货）
                receivedCount > 0 && receivedCount < nonRefundCount -> {
                    val hint = if (totalCount > 1) "(含${receivedCount}件已完成)" else ""
                    "已完成" + hint to "#FF4CAF50"
                }
                // 有商品已送达
                deliveredCount > 0 -> {
                    val hint = if (totalCount > 1) "(含${deliveredCount}件已送达)" else ""
                    "已送达" + hint to "#FF4CAF50"
                }
                // 有商品已发货
                shippedCount > 0 -> {
                    val hint = if (totalCount > 1) "(含${shippedCount}件已发货)" else ""
                    "已发货" + hint to "#FF333333"
                }
                // 待发货（全部非退款商品都是待发货）
                pendingCount > 0 && activeCount == pendingCount -> "待发货" to "#FF4CAF50"
                // 默认
                else -> "待发货" to "#FF999999"
            }

            status.text = statusText
            status.visibility = if (statusText.isNotEmpty()) View.VISIBLE else View.GONE
            try {
                status.setTextColor(Color.parseColor(statusColor))
            } catch (_: Exception) {}

            // 设置商品列表
            productContainer.removeAllViews()

            // 按商家分组显示商品
            val groupedItems = order.items?.groupBy { it.storeId ?: 0L } ?: emptyMap()

            groupedItems.forEach { (storeId, items) ->
                // 商品列表中不再显示商家名称

                // 显示该商家的商品
                items.take(5).forEach { item ->
                    val productView = createProductItemView(
                        item.productImage ?: item.productImageUrl,
                        item.productTitle ?: item.productName ?: "",
                        item.skuAttrs?.takeIf { it.isNotBlank() } ?: "默认规格",
                        item.quantity,
                        item.unitPrice,
                        item.shippingStatus,
                        item.trackingNumber,
                        item.refundStatus
                    )
                    productContainer.addView(productView)
                }

                // 如果有更多商品，显示提示
                if (items.size > 5) {
                    val moreText = TextView(itemView.context).apply {
                        text = "...还有${items.size - 5}件商品"
                        setTextColor(Color.parseColor("#FF999999"))
                        textSize = 12f
                        setPadding(dpToPx(16), dpToPx(4), dpToPx(16), dpToPx(4))
                    }
                    productContainer.addView(moreText)
                }
            }

            // 设置总价（如果有优惠券，显示折扣后的实付金额）
            val total = order.totalAmount.toDoubleOrNull() ?: 0.0
            val discount = order.couponDiscount?.toDoubleOrNull() ?: 0.0
            val actualPay = total - discount
            if (discount > 0) {
                // 直接显示折扣后的价格
                totalPrice.text = "¥${String.format("%.2f", actualPay)}"
                totalPrice.setTextColor(Color.parseColor("#FFFF4444"))
            } else {
                totalPrice.text = "¥${order.totalAmount}"
            }

            // 设置商品数量
            val totalQty = order.items?.sumOf { it.quantity } ?: 0
            itemCount.text = "(${totalQty}件)"

            // 设置时间（UTC转中国时区）和倒计时
            when {
                orderStatus == OrderStatus.EXPIRED -> {
                    orderTime.visibility = View.VISIBLE
                    orderCountdown.visibility = View.GONE
                    orderTime.text = "已过期：${order.getExpireTimeFormatted()}"
                    orderTime.setTextColor(Color.parseColor("#FFFF4444"))
                }
                order.shouldShowCountdown() -> {
                    orderTime.visibility = View.GONE
                    orderCountdown.visibility = View.VISIBLE
                    // 启动倒计时
                    startCountdown(order)
                }
                else -> {
                    orderTime.visibility = View.VISIBLE
                    orderCountdown.visibility = View.GONE
                    try {
                        val timeStr = order.createdAt
                        if (timeStr.length >= 19) {
                            val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss")
                            inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                            val date = inputFormat.parse(timeStr.substring(0, 19))

                            val outputFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
                            outputFormat.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
                            orderTime.text = outputFormat.format(date)
                        } else {
                            orderTime.text = timeStr
                        }
                    } catch (_: Exception) {
                        orderTime.text = order.createdAt
                    }
                    orderTime.setTextColor(Color.parseColor("#FF999999"))
                }
            }

            // 根据状态显示/隐藏按钮 - 使用 baseStatus 进行匹配
            // 检查是否有未收货的非退款商品（DELIVERED状态）
            val hasUnreceivedNonRefundItems = order.items?.any {
                it.shippingStatus == "DELIVERED" &&
                it.refundStatus != "REFUNDED" &&
                it.refundStatus != "APPROVED" &&
                it.refundStatus !in listOf("PENDING", "REQUESTED", "PROCESSING", "AUTO_APPROVED")
            } == true
            
            when (baseStatus) {
                "PENDING" -> {
                    payBtn.visibility = View.VISIBLE
                    confirmBtn.visibility = View.GONE
                }
                "EXPIRED", "CANCELLED" -> {
                    // 已过期/已取消：隐藏所有操作按钮
                    payBtn.visibility = View.GONE
                    confirmBtn.visibility = View.GONE
                }
                // 仅“已送达”且有未收货的商品时才显示确认收货
                "DELIVERED" -> {
                    payBtn.visibility = View.GONE
                    // 如果所有商品都已收货，则不显示确认收货按钮
                    confirmBtn.visibility = if (hasUnreceivedNonRefundItems) View.VISIBLE else View.GONE
                }
                "REFUND_PENDING", "PARTIAL_REFUND_COMPLETED" -> {
                    // 退款中：隐藏所有操作按钮
                    payBtn.visibility = View.GONE
                    confirmBtn.visibility = View.GONE
                }
                "REFUND_REJECTED" -> {
                    // 拒绝退款：可以重新申请退款
                    payBtn.visibility = View.GONE
                    confirmBtn.visibility = View.GONE
                }
                else -> {
                    payBtn.visibility = View.GONE
                    confirmBtn.visibility = View.GONE
                }
            }

            // 设置点击事件
            itemView.setOnClickListener { onOrderClick(order) }
            payBtn.setOnClickListener { onPayClick(order) }
            // 点击"去确认收货"按钮跳转到订单详情页，让用户在详情页确认收货
            confirmBtn.setOnClickListener { onDetailClick(order) }
            detailBtn.setOnClickListener { onDetailClick(order) }
        }

        /**
         * 计算订单的显示状态
         * 根据退款商品的实际状态综合判断
         */
        private fun calculateOrderDisplayStatus(order: Order, originalStatus: OrderStatus): String {
            // 如果原始状态不是退款相关，直接返回原状态名称
            if (originalStatus != OrderStatus.REFUND_PENDING) {
                return originalStatus.value
            }

            // 检查是否有退款相关的订单项
            val refundingItems = order.items?.filter {
                it.refundStatus in listOf("REQUESTED", "APPROVED", "REFUNDED")
            } ?: emptyList()

            if (refundingItems.isEmpty()) {
                return originalStatus.value
            }

            // 关键判断：有商品没有申请过退款，保持原始订单状态，不显示部分退款状态
            val nonRefundItems = order.items?.filter { it.refundStatus == "NONE" } ?: emptyList()
            if (nonRefundItems.isNotEmpty()) {
                return originalStatus.value
            }

            // 检查各状态的商品数量
            val approvedCount = order.items?.count {
                it.refundStatus in listOf("APPROVED", "REFUNDED")
            } ?: 0
            val rejectedCount = order.items?.count {
                it.refundStatus == "REJECTED"
            } ?: 0
            val pendingCount = order.items?.count {
                it.refundStatus == "REQUESTED"
            } ?: 0

            // 统计所有有退款申请的商品的退款数量
            val totalRefundItems = order.items?.filter {
                it.refundStatus in listOf("REQUESTED", "APPROVED", "REFUNDED", "REJECTED")
            }?.size ?: 0

            // 如果没有退款相关的订单项，返回原始状态
            if (totalRefundItems == 0) {
                return originalStatus.value
            }

            return when {
                pendingCount > 0 -> "REFUND_PENDING"  // 还有待处理
                approvedCount > 0 && rejectedCount > 0 -> "PARTIAL_REFUND_COMPLETED"  // 部分同意部分拒绝
                approvedCount > 0 -> "REFUNDED"  // 全部同意
                rejectedCount > 0 -> "REFUND_REJECTED"  // 全部拒绝
                else -> originalStatus.value
            }
        }

        private fun startCountdown(order: Order) {
            currentOrderId = order.id
            updateCountdown(order.formatRemainingTime())

            currentRunnable = object : Runnable {
                override fun run() {
                    val currentOrder = orders.find { it.id == currentOrderId }
                    if (currentOrder != null) {
                        if (currentOrder.shouldShowCountdown()) {
                            updateCountdown(currentOrder.formatRemainingTime())
                            handler.postDelayed(this, 1000)
                        } else {
                            // 订单已过期，停止倒计时并更新UI
                            stopCountdown()
                            notifyItemRangeChanged(0, orders.size)
                            if (lastExpiredOrderId != currentOrderId) {
                                lastExpiredOrderId = currentOrderId
                                // 调用后端更新订单状态
                                expireOrder(currentOrderId)
                                onOrderExpired?.invoke()
                            }
                        }
                    }
                }
            }
            handler.post(currentRunnable!!)
        }

        /**
         * 订单过期时调用后端更新状态并恢复优惠券
         * 先更新订单状态为EXPIRED，再恢复优惠券
         */
        private fun expireOrder(orderId: Long) {
            Log.d(TAG, "expireOrder: 订单过期，orderId=$orderId")

            // 第一步：更新订单状态为 EXPIRED
            api?.updateOrderStatus(orderId, "EXPIRED")?.enqueue(object : retrofit2.Callback<Map<String, Any>> {
                override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                    if (response.isSuccessful) {
                        Log.d(TAG, "expireOrder: 订单状态更新成功，orderId=$orderId")
                        // 第二步：恢复优惠券
                        restoreCoupon(orderId)
                    } else {
                        Log.e(TAG, "expireOrder: 订单状态更新失败，orderId=$orderId, code=${response.code()}")
                    }
                }

                override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                    Log.e(TAG, "expireOrder: 网络请求失败，orderId=$orderId, error=${t.message}")
                }
            })
        }

        /**
         * 恢复订单使用的优惠券
         */
        private fun restoreCoupon(orderId: Long) {
            api?.restoreCoupon(orderId)?.enqueue(object : retrofit2.Callback<Map<String, Any>> {
                override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                    if (response.isSuccessful) {
                        val body = response.body()
                        val couponRestored = (body?.get("couponRestored") as? Number)?.toInt() ?: 0
                        Log.d(TAG, "restoreCoupon: 优惠券恢复完成，orderId=$orderId, couponRestored=$couponRestored")
                    } else {
                        Log.e(TAG, "restoreCoupon: 优惠券恢复失败，orderId=$orderId, code=${response.code()}")
                    }
                    // 无论优惠券恢复成功与否，都刷新订单列表
                    onOrderExpired?.invoke()
                }

                override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                    Log.e(TAG, "restoreCoupon: 网络请求失败，orderId=$orderId, error=${t.message}")
                    // 刷新订单列表
                    onOrderExpired?.invoke()
                }
            })
        }

        fun stopCountdown() {
            currentRunnable?.let { handler.removeCallbacks(it) }
            currentRunnable = null
        }

        fun updateCountdown(remainingTime: String) {
            orderCountdown.text = "剩余 $remainingTime"
        }

        private fun createProductItemView(
            imageUrl: String?,
            name: String,
            spec: String,
            qty: Int,
            unitPrice: String?,
            shippingStatus: String? = null,
            trackingNumber: String? = null,
            refundStatus: String? = null
        ): View {
            val productView = LayoutInflater.from(itemView.context)
                .inflate(R.layout.item_order_product, productContainer, false)

            val imageView = productView.findViewById<ImageView>(R.id.productImage)
            val nameView = productView.findViewById<TextView>(R.id.productName)
            val specView = productView.findViewById<TextView>(R.id.productSpec)
            val qtyView = productView.findViewById<TextView>(R.id.productQty)
            val priceView = productView.findViewById<TextView>(R.id.productPrice)
            val shippingStatusView = productView.findViewById<TextView>(R.id.productShippingStatus)
            val refundStatusView = productView.findViewById<TextView>(R.id.productRefundStatus)

            if (!imageUrl.isNullOrEmpty()) {
                ImageLoader.loadImage(itemView.context, imageUrl, imageView)
            } else {
                imageView.setImageResource(R.drawable.bg_image_placeholder)
            }

            nameView.text = name
            specView.text = spec.takeIf { it.isNotBlank() } ?: "默认规格"
            qtyView.text = "×$qty"

            // 设置商品单价
            priceView.text = "¥${unitPrice ?: "0.00"}"

            // 显示发货状态
            if (!shippingStatus.isNullOrBlank() && shippingStatus != "PENDING") {
                val shippingStatusEnum = ShippingStatus.fromValue(shippingStatus)
                shippingStatusView.visibility = View.VISIBLE
                shippingStatusView.text = shippingStatusEnum.displayName

                // 根据发货状态设置颜色
                val statusColor = when (shippingStatusEnum) {
                    ShippingStatus.SHIPPED -> "#FF2196F3"  // 蓝色-已发货
                    ShippingStatus.DELIVERED -> "#FF4CAF50"  // 绿色-已送达
                    ShippingStatus.RECEIVED -> "#FF4CAF50"  // 绿色-已收货
                    ShippingStatus.PREPARING -> "#FFFF9800"  // 橙色-准备中
                    else -> "#FF999999"
                }
                try {
                    shippingStatusView.setTextColor(Color.parseColor(statusColor))
                } catch (_: Exception) {}

                // 列表只显示发货状态文本，物流单号在订单详情页面显示
                // 保持只显示 ${shippingStatusEnum.displayName}
                // 如果需要显示物流单号，请在订单详情页面处理
            } else {
                shippingStatusView.visibility = View.GONE
            }

            // 显示退款状态（独立显示）
            if (!refundStatus.isNullOrBlank() && refundStatus != "NONE") {
                val refundStatusUpper = refundStatus.uppercase()
                val refundText = when (refundStatusUpper) {
                    "REQUESTED" -> "退款申请中"
                    "APPROVED" -> "已同意退款"
                    "REFUNDED" -> "已退款"
                    "REJECTED" -> "退款被拒绝"
                    else -> refundStatus
                }
                refundStatusView.visibility = View.VISIBLE
                refundStatusView.text = refundText

                // 根据退款状态设置颜色
                try {
                    when (refundStatusUpper) {
                        "REQUESTED" -> refundStatusView.setTextColor(Color.parseColor("#FFFFA500"))  // 橙色
                        "APPROVED", "REFUNDED" -> refundStatusView.setTextColor(Color.parseColor("#FF4CAF50"))  // 绿色
                        "REJECTED" -> refundStatusView.setTextColor(Color.parseColor("#FFF44336"))  // 红色
                    }
                } catch (_: Exception) {}
            } else {
                refundStatusView.visibility = View.GONE
            }

            return productView
        }

        /**
         * 创建商家标题视图
         */
        private fun createStoreHeaderView(storeName: String): View {
            val headerView = LinearLayout(itemView.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpToPx(16), dpToPx(8), dpToPx(16), dpToPx(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val icon = TextView(itemView.context).apply {
                text = "🏪"
                textSize = 16f
                setPadding(0, 0, dpToPx(8), 0)
            }

            val name = TextView(itemView.context).apply {
                text = storeName
                setTextColor(Color.parseColor("#FF333333"))
                textSize = 14f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }

            headerView.addView(icon)
            headerView.addView(name)

            return headerView
        }

        private fun View.dpToPx(dp: Int): Int {
            return (dp * resources.displayMetrics.density).toInt()
        }
    }
}
