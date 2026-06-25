package com.tiktok.android_app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import android.app.AlertDialog
import android.os.Looper
import android.widget.EditText
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.tiktok.android_app.model.Order
import com.tiktok.android_app.model.OrderItem
import com.tiktok.android_app.model.OrderMerchant
import com.tiktok.android_app.model.OrderStatus
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.CreateReviewRequest
import com.tiktok.android_app.network.UpdateReviewRequest
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import retrofit2.Call
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * 订单详情页面 - 显示订单的完整信息
 */
class OrderDetailActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ORDER_ID = "extra_order_id"
        const val EXTRA_ORDER_NO = "extra_order_no"
        const val EXTRA_PAYMENT_AMOUNT = "extra_payment_amount"
        const val EXTRA_PAYMENT_METHOD = "extra_payment_method"
        const val EXTRA_PAYMENT_TIME = "extra_payment_time"

        // 购物车刷新广播Action
        const val ACTION_CART_REFRESH = "com.tiktok.android_app.CART_REFRESH"
        const val EXTRA_REFRESH_REASON = "refresh_reason"
        const val REASON_ORDER_PAID = "order_paid"

        // 订单列表刷新广播Action
        const val ACTION_ORDER_REFRESH = "com.tiktok.android_app.ORDER_REFRESH"
    }

    private lateinit var backBtn: View
    private lateinit var titleTv: TextView
    private lateinit var statusTv: TextView
    private lateinit var orderNoTv: TextView
    private lateinit var totalPriceTv: TextView
    private lateinit var shippingFeeTv: TextView
    private lateinit var couponDiscountRow: View
    private lateinit var couponDiscountTv: TextView
    private lateinit var actualPaymentTv: TextView
    private lateinit var paymentMethodTv: TextView
    private lateinit var recipientTv: TextView
    private lateinit var phoneTv: TextView
    private lateinit var addressTv: TextView
    private lateinit var remarkTv: TextView
    private lateinit var createdAtTv: TextView
    private lateinit var productsRecycler: RecyclerView
    private lateinit var refundStatusHint: TextView
    private lateinit var loadingView: View
    private lateinit var contentView: View
    private lateinit var emptyView: View
    private lateinit var payBtn: View
    private lateinit var cancelBtn: View
    private lateinit var refundBtn: View
    private lateinit var refundStatusBtn: View
    private lateinit var orderCountdown: TextView

    private val api by lazy { ApiClient.createService(MallApi::class.java) }
    private val mallDebugApi by lazy { ApiClient.createMallDebugService(MallApi::class.java) }  // 直接访问商城服务的调试API
    private var orderId: Long = 0L
    private var currentOrder: Order? = null

    // 倒计时相关
    private val handler = Handler(Looper.getMainLooper())
    private var countdownRunnable: Runnable? = null
    private var lastExpiredOrderId: Long = -1  // 防止重复触发过期处理

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_order_detail)

        // 设置状态栏图标为深色
        try {
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        orderId = intent.getLongExtra(EXTRA_ORDER_ID, 0L)

        initViews()
        setupRecyclerView()
        setupClickListeners()

        if (orderId > 0L) {
            loadOrderDetail()
        } else {
            showEmptyState()
        }
    }

    private fun initViews() {
        backBtn = findViewById(R.id.orderDetailBackBtn)
        titleTv = findViewById(R.id.orderDetailTitle)
        statusTv = findViewById(R.id.orderStatus)
        orderNoTv = findViewById(R.id.orderNumberValue)
        totalPriceTv = findViewById(R.id.orderTotalPrice)
        shippingFeeTv = findViewById(R.id.orderShippingFee)
        couponDiscountRow = findViewById(R.id.couponDiscountRow)
        couponDiscountTv = findViewById(R.id.orderCouponDiscount)
        actualPaymentTv = findViewById(R.id.orderActualPayment)
        paymentMethodTv = findViewById(R.id.orderPaymentMethod)
        recipientTv = findViewById(R.id.orderRecipient)
        phoneTv = findViewById(R.id.orderPhone)
        addressTv = findViewById(R.id.orderAddress)
        remarkTv = findViewById(R.id.orderRemark)
        createdAtTv = findViewById(R.id.orderCreatedAt)
        productsRecycler = findViewById(R.id.orderProductsRecycler)
        refundStatusHint = findViewById(R.id.refundStatusHint)
        loadingView = findViewById(R.id.orderDetailLoading)
        contentView = findViewById(R.id.orderDetailContent)
        emptyView = findViewById(R.id.orderDetailEmpty)
        payBtn = findViewById(R.id.orderPayBtn)
        cancelBtn = findViewById(R.id.orderCancelBtn)
        refundBtn = findViewById(R.id.orderRefundBtn)
        refundStatusBtn = findViewById(R.id.orderRefundStatusBtn)
        orderCountdown = findViewById(R.id.orderCountdown)
    }

    private fun setupRecyclerView() {
        productsRecycler.layoutManager = LinearLayoutManager(this)
    }

    private fun setupClickListeners() {
        // 返回按钮
        backBtn.setOnClickListener {
            finish()
        }

        // 复制订单号（点击整个容器）
        findViewById<LinearLayout>(R.id.copyOrderNumberContainer)?.setOnClickListener {
            val orderNo = orderNoTv.text.toString()
            if (orderNo.isNotEmpty() && orderNo != "--") {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("order_no", orderNo)
                clipboard.setPrimaryClip(clip)
                UnifiedToast.showSuccessCenter(this, "订单号已复制", ColorTheme.DARK_TRANSPARENT)
            }
        }

        // 去支付按钮
        payBtn.setOnClickListener {
            payOrder()
        }

        // 取消订单按钮
        cancelBtn.setOnClickListener {
            showCancelOrderDialog()
        }

        // 申请退款按钮
        refundBtn.setOnClickListener {
            applyForRefund()
        }

        // 查看退款状态按钮
        refundStatusBtn.setOnClickListener {
            viewRefundStatus()
        }
    }

    private fun loadOrderDetail() {
        showLoading()

        // 使用返回计算后状态的新接口
        api.getOrderDetailWithCalculatedStatus(orderId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                hideLoading()

                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        if (body != null) {
                            val order = parseOrder(body)
                            currentOrder = order // 先保存到 currentOrder
                            displayOrderInfo(order)
                            // 在UI更新后检查退款状态
                            checkRefundStatus()
                        } else {
                            showEmptyState()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        UnifiedToast.showError(this@OrderDetailActivity, "解析订单数据失败", ColorTheme.DARK_TRANSPARENT)
                    }
                } else {
                    UnifiedToast.showError(this@OrderDetailActivity, "获取订单详情失败：${response.code()}", ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                hideLoading()
                UnifiedToast.showError(this@OrderDetailActivity, "网络请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    private fun parseOrder(map: Map<String, Any>): Order {
        val items = mutableListOf<OrderItem>()

        try {
            val itemsList = map["items"] as? List<Map<String, Any>>
            itemsList?.forEach { itemMap ->
                val item = OrderItem(
                    id = (itemMap["id"] as? Number)?.toLong() ?: 0L,
                    orderId = (itemMap["orderId"] as? Number)?.toLong() ?: 0L,
                    skuId = (itemMap["skuId"] as? Number)?.toLong(),
                    productId = (itemMap["productId"] as? Number)?.toLong() ?: 0L,
                    storeId = (itemMap["storeId"] as? Number)?.toLong(),
                    productTitle = itemMap["productTitle"] as? String,
                    productImage = itemMap["productImage"] as? String,
                    skuAttrs = itemMap["skuAttrs"] as? String,
                    quantity = (itemMap["quantity"] as? Number)?.toInt() ?: 0,
                    unitPrice = itemMap["unitPrice"]?.toString() ?: "0.00",
                    totalPrice = itemMap["totalPrice"]?.toString() ?: "0.00",
                    shippingStatus = itemMap["shippingStatus"] as? String ?: "PENDING",
                    shippedAt = itemMap["shippedAt"] as? String,
                    deliveredAt = itemMap["deliveredAt"] as? String,
                    reviewed = itemMap["reviewed"] as? Boolean ?: false,
                    reviewId = (itemMap["reviewId"] as? Number)?.toLong(),
                    trackingCompany = itemMap["trackingCompany"] as? String,
                    trackingNumber = itemMap["trackingNumber"] as? String,
                    logisticsInfo = itemMap["logisticsInfo"] as? String,
                    refundStatus = itemMap["refundStatus"] as? String ?: "NONE",
                    refundRequestId = (itemMap["refundRequestId"] as? Number)?.toLong(),
                    productName = itemMap["productName"] as? String,
                    productImageUrl = itemMap["productImageUrl"] as? String,
                    storeName = itemMap["storeName"] as? String,
                    createdAt = itemMap["createdAt"]?.toString() ?: ""
                )
                items.add(item)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 解析 orderMerchants 退款信息
        val merchants = mutableListOf<OrderMerchant>()
        try {
            val merchantsList = map["orderMerchants"] as? List<Map<String, Any>>
            merchantsList?.forEach { merchantMap ->
                val merchant = OrderMerchant(
                    id = (merchantMap["id"] as? Number)?.toLong() ?: 0L,
                    orderId = (merchantMap["orderId"] as? Number)?.toLong() ?: 0L,
                    storeId = (merchantMap["storeId"] as? Number)?.toLong() ?: 0L,
                    storeName = merchantMap["storeName"] as? String,
                    subtotal = merchantMap["subtotal"]?.toString() ?: "0.00",
                    shippingFee = merchantMap["shippingFee"]?.toString() ?: "0.00",
                    status = merchantMap["status"] as? String ?: "PENDING",
                    refundStatus = merchantMap["refundStatus"] as? String ?: "NONE",
                    totalRefundAmount = merchantMap["totalRefundAmount"]?.toString() ?: "0.00",
                    pendingRefundAmount = merchantMap["pendingRefundAmount"]?.toString() ?: "0.00",
                    merchantRemark = merchantMap["merchantRemark"] as? String,
                    createdAt = merchantMap["createdAt"]?.toString() ?: "",
                    updatedAt = merchantMap["updatedAt"]?.toString() ?: ""
                )
                merchants.add(merchant)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return Order(
            id = (map["id"] as? Number)?.toLong() ?: 0L,
            orderNo = map["orderNo"]?.toString() ?: "",
            userId = (map["userId"] as? Number)?.toLong() ?: 0L,
            totalAmount = map["totalAmount"]?.toString() ?: "0.00",
            paidAmount = map["paidAmount"]?.toString() ?: "0.00",
            status = map["status"]?.toString() ?: "PENDING",
            displayStatus = map["displayStatus"] as? String,
            originalStatus = map["originalStatus"] as? String,
            paymentMethod = map["paymentMethod"] as? String,
            shippingAddressId = (map["shippingAddressId"] as? Number)?.toLong(),
            remark = map["remark"] as? String,
            shippingFee = map["shippingFee"]?.toString() ?: "0.00",
            shippingRecipient = map["shippingRecipient"] as? String,
            shippingPhone = map["shippingPhone"] as? String,
            shippingAddressText = map["shippingAddressText"] as? String,
            storeId = (map["storeId"] as? Number)?.toLong(),
            storeName = map["storeName"] as? String,
            couponId = (map["couponId"] as? Number)?.toLong(),
            couponDiscount = map["couponDiscount"]?.toString(),
            expireAt = map["expireAt"] as? String,
            alipayTradeNo = map["alipayTradeNo"] as? String,
            createdAt = map["createdAt"]?.toString() ?: "",
            updatedAt = map["updatedAt"]?.toString() ?: "",
            items = items,
            merchants = merchants
        )
    }

    private fun displayOrderInfo(order: Order) {
        showContent()

        // 保存当前订单信息
        currentOrder = order

        // 优先使用后端返回的 displayStatus，如果为空则使用 originalStatus，最后才用 status
        // 关键：如果原始状态是 EXPIRED，必须保持过期状态
        val displayStatus = order.displayStatus ?: order.originalStatus ?: order.status

        // 关键判断：如果原始订单状态是 EXPIRED，必须保持过期状态
        // 不能因为 displayStatus 而改变过期订单的状态
        val baseStatus = if (order.status == "EXPIRED" || displayStatus == "EXPIRED") {
            "EXPIRED"
        } else {
            displayStatus
        }

        // 日志记录用于调试
        Log.d("OrderDetailActivity", "displayOrderInfo: status=${order.status}, displayStatus=${order.displayStatus}, originalStatus=${order.originalStatus}, finalDisplayStatus=$displayStatus, baseStatus=$baseStatus")
        
        // 提取基础状态（去掉"(退款全部被拒绝)"后缀）
        // 注意：如果 baseStatus 是 EXPIRED，不需要处理后缀
        val isAllRejected = baseStatus.contains("退款全部被拒绝")
        val cleanBaseStatus = if (isAllRejected && baseStatus != "EXPIRED") {
            baseStatus.substringBefore("(退款全部被拒绝)").trim()
        } else {
            baseStatus
        }

        // 获取原始订单状态（用于按钮显示逻辑）- 使用干净的基础状态解析
        val orderStatus = OrderStatus.fromValue(cleanBaseStatus)

        // 获取显示状态的显示名称 - 使用干净的基础状态解析
        val displayStatusEnum = OrderStatus.fromValue(cleanBaseStatus)

        // 添加日志帮助调试
        Log.d("OrderDetailActivity", "displayOrderInfo: cleanBaseStatus=$cleanBaseStatus, orderStatus=$orderStatus")

        // 分析商品状态（区分退款商品与非退款商品）
        val items = order.items ?: emptyList()

        // 先按退款状态分类（退款相关状态：退款中/已同意/已退款/待处理）
        val refundRelatedStatuses = setOf("PENDING", "REQUESTED", "PROCESSING", "AUTO_APPROVED", "APPROVED", "REFUNDED")
        val refundedStatuses = setOf("APPROVED", "REFUNDED")
        val nonRefundItems = items.filter {
            it.refundStatus !in refundRelatedStatuses
        }
        val refundingItems = items.filter {
            it.refundStatus in setOf("PENDING", "REQUESTED", "PROCESSING", "AUTO_APPROVED")
        }
        val refundedItems = items.filter {
            it.refundStatus in refundedStatuses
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

        statusTv.text = statusText
        try {
            statusTv.setTextColor(Color.parseColor(statusColor))
        } catch (_: Exception) {}

        // 订单号
        orderNoTv.text = order.orderNo

        // 价格信息
        totalPriceTv.text = "¥${order.totalAmount}"
        shippingFeeTv.text = "¥${order.shippingFee}"

        // 优惠券优惠（如果有）
        val discount = order.couponDiscount?.toDoubleOrNull() ?: 0.0
        if (discount > 0) {
            couponDiscountRow.visibility = View.VISIBLE
            couponDiscountTv.text = "-¥${String.format("%.2f", discount)}"
        } else {
            couponDiscountRow.visibility = View.GONE
        }

        // 实际支付（总价+运费-优惠）
        try {
            val total = order.totalAmount.toDoubleOrNull() ?: 0.0
            val shipping = order.shippingFee.toDoubleOrNull() ?: 0.0
            val actual = total + shipping - discount
            actualPaymentTv.text = "¥${String.format("%.2f", actual)}"
        } catch (_: Exception) {
            actualPaymentTv.text = "¥${order.totalAmount}"
        }

        // 支付方式
        val paymentMethod = when (order.paymentMethod?.uppercase()) {
            "ALIPAY" -> "支付宝"
            "WECHAT" -> "微信支付"
            "MOCK" -> "模拟支付"
            else -> order.paymentMethod ?: "--"
        }
        paymentMethodTv.text = paymentMethod

        // 收货人信息
        recipientTv.text = order.shippingRecipient ?: "--"
        phoneTv.text = order.shippingPhone ?: "--"

        // 收货地址
        addressTv.text = order.shippingAddressText ?: "--"

        // 备注（如果为空则显示灰色"无"）
        val remarkText = order.remark?.takeIf { it.isNotBlank() } ?: "无"
        remarkTv.text = remarkText
        remarkTv.setTextColor(
            if (remarkText == "无") {
                android.graphics.Color.parseColor("#FF999999")
            } else {
                android.graphics.Color.parseColor("#FF333333")
            }
        )

        // 创建时间（将UTC时间转换为北京时间，UTC+8）
        try {
            val timeStr = order.createdAt
            if (timeStr.length >= 19) {
                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss")
                inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                val date = inputFormat.parse(timeStr.substring(0, 19))

                val outputFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
                outputFormat.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
                createdAtTv.text = date?.let { outputFormat.format(it) } ?: timeStr
            } else {
                createdAtTv.text = timeStr
            }
        } catch (_: Exception) {
            createdAtTv.text = order.createdAt
        }

        // 显示商品列表
        displayProducts(order.items ?: emptyList())

        // 检查是否有可退款的商品（refundStatus == "NONE" 且未确认收货）
        // 注意：已确认收货（RECEIVED）的商品不能申请退款
        val availableRefundItems = order.items?.filter {
            it.refundStatus == "NONE" && it.shippingStatus != "RECEIVED"
        } ?: emptyList()
        val hasAvailableRefund = availableRefundItems.isNotEmpty()

        // 根据状态显示/隐藏按钮
        when {
            orderStatus == OrderStatus.EXPIRED || order.status == "EXPIRED" -> {
                // 已过期：隐藏所有操作按钮
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                refundBtn.visibility = View.GONE
                refundStatusBtn.visibility = View.GONE
            }
            isAllRejected -> {
                // 退款全部被拒绝：检查是否还有可退款的商品
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                // 如果还有可退款的商品，显示退款按钮；否则只显示退款状态按钮
                refundBtn.visibility = if (hasAvailableRefund) View.VISIBLE else View.GONE
                refundStatusBtn.visibility = View.VISIBLE
            }
            orderStatus == OrderStatus.PENDING -> {
                payBtn.visibility = View.VISIBLE
                cancelBtn.visibility = View.VISIBLE
                refundBtn.visibility = View.GONE
                refundStatusBtn.visibility = View.GONE
            }
            orderStatus == OrderStatus.PENDING_SHIPPED -> {
                // 待发货：隐藏支付按钮，根据是否有可退款商品决定退款按钮
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                refundBtn.visibility = if (hasAvailableRefund) View.VISIBLE else View.GONE
                refundStatusBtn.visibility = View.GONE
            }
            orderStatus == OrderStatus.SHIPPED -> {
                // 已发货：隐藏支付按钮，根据是否有可退款商品决定退款按钮
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                refundBtn.visibility = if (hasAvailableRefund) View.VISIBLE else View.GONE
                refundStatusBtn.visibility = View.GONE
            }
            orderStatus == OrderStatus.DELIVERED -> {
                // 已送达：隐藏确认收货按钮（每个商品单独确认）
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                refundBtn.visibility = if (hasAvailableRefund) View.VISIBLE else View.GONE
                refundStatusBtn.visibility = View.GONE
            }
            orderStatus == OrderStatus.REFUND_PENDING || orderStatus == OrderStatus.PARTIAL_REFUND_COMPLETED -> {
                // 退款中/部分退款完成：隐藏支付按钮，显示查看退款状态按钮
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                refundBtn.visibility = View.GONE
                refundStatusBtn.visibility = View.VISIBLE
            }
            orderStatus == OrderStatus.REFUNDED -> {
                // 已退款：隐藏所有操作按钮
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                refundBtn.visibility = View.GONE
                refundStatusBtn.visibility = View.GONE
            }
            orderStatus == OrderStatus.CANCELLED -> {
                // 已取消：隐藏所有操作按钮，不显示退款按钮
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                refundBtn.visibility = View.GONE
                refundStatusBtn.visibility = View.GONE
            }
            else -> {
                // 其他未知状态：隐藏所有操作按钮
                Log.w("OrderDetailActivity", "displayOrderInfo: 未知订单状态 orderStatus=$orderStatus, order.status=${order.status}")
                payBtn.visibility = View.GONE
                cancelBtn.visibility = View.GONE
                refundBtn.visibility = View.GONE
                refundStatusBtn.visibility = View.GONE
            }
        }

        // 处理倒计时显示
        handleCountdownDisplay()
    }

    /**
     * 处理倒计时显示逻辑
     * 根据订单状态显示/隐藏倒计时，并启动/停止倒计时
     */
    private fun handleCountdownDisplay() {
        val order = currentOrder ?: return

        when {
            order.shouldShowCountdown() -> {
                // 待支付且未过期：显示倒计时，启动倒计时
                orderCountdown.visibility = View.VISIBLE
                startCountdown()
            }
            order.status == "EXPIRED" -> {
                // 已过期：隐藏倒计时，停止倒计时
                orderCountdown.visibility = View.GONE
                stopCountdown()
            }
            else -> {
                // 其他状态：隐藏倒计时
                orderCountdown.visibility = View.GONE
                stopCountdown()
            }
        }
    }

    /**
     * 启动倒计时
     * 与订单列表页面的倒计时逻辑保持一致
     */
    private fun startCountdown() {
        // 先停止之前的倒计时
        stopCountdown()

        val order = currentOrder ?: return
        if (!order.shouldShowCountdown()) return

        updateCountdownDisplay(order.formatRemainingTime())

        countdownRunnable = object : Runnable {
            override fun run() {
                val currentOrderObj = currentOrder ?: return

                if (currentOrderObj.shouldShowCountdown()) {
                    // 实时计算剩余时间（使用当前时间）
                    updateCountdownDisplay(currentOrderObj.formatRemainingTime())
                    handler.postDelayed(this, 1000)
                } else {
                    // 订单已过期，停止倒计时并更新订单状态
                    stopCountdown()
                    // 防止重复触发过期处理
                    if (lastExpiredOrderId != orderId) {
                        lastExpiredOrderId = orderId
                        onOrderExpired(orderId)
                    }
                }
            }
        }
        handler.post(countdownRunnable!!)
    }

    /**
     * 停止倒计时
     */
    private fun stopCountdown() {
        countdownRunnable?.let { handler.removeCallbacks(it) }
        countdownRunnable = null
    }

    /**
     * 更新倒计时显示
     */
    private fun updateCountdownDisplay(remainingTime: String) {
        orderCountdown.text = "剩余 $remainingTime"
    }

    /**
     * 订单过期时的处理
     * 与订单列表页面的过期处理逻辑保持一致
     * 1. 调用后端更新订单状态为 EXPIRED
     * 2. 恢复优惠券
     * 3. 刷新订单详情
     * 4. 发送广播通知订单列表刷新
     */
    private fun onOrderExpired(orderId: Long) {
        Log.d("OrderDetailActivity", "订单已过期，orderId=$orderId")

        // 第一步：更新订单状态为 EXPIRED
        api.updateOrderStatus(orderId, "EXPIRED").enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    Log.d("OrderDetailActivity", "订单状态更新成功，orderId=$orderId")
                    // 第二步：恢复优惠券
                    restoreCoupon(orderId)
                } else {
                    Log.e("OrderDetailActivity", "订单状态更新失败，orderId=$orderId, code=${response.code()}")
                    // 即使更新失败，也刷新订单详情
                    refreshOrderDetail()
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                Log.e("OrderDetailActivity", "订单状态更新网络请求失败，orderId=$orderId, error=${t.message}")
                // 网络失败时也刷新订单详情
                refreshOrderDetail()
            }
        })
    }

    /**
     * 恢复订单使用的优惠券
     */
    private fun restoreCoupon(orderId: Long) {
        api.restoreCoupon(orderId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    val body = response.body()
                    val couponRestored = (body?.get("couponRestored") as? Number)?.toInt() ?: 0
                    Log.d("OrderDetailActivity", "优惠券恢复完成，orderId=$orderId, couponRestored=$couponRestored")
                } else {
                    Log.e("OrderDetailActivity", "优惠券恢复失败，orderId=$orderId, code=${response.code()}")
                }
                // 无论优惠券恢复成功与否，都刷新订单详情
                refreshOrderDetail()
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                Log.e("OrderDetailActivity", "优惠券恢复网络请求失败，orderId=$orderId, error=${t.message}")
                // 刷新订单详情
                refreshOrderDetail()
            }
        })
    }

    /**
     * 刷新订单详情
     */
    private fun refreshOrderDetail() {
        // 重置过期标记，允许下次过期处理
        lastExpiredOrderId = -1
        // 刷新订单详情
        loadOrderDetail()
        // 发送订单刷新广播，让订单列表页面也刷新
        sendOrderRefreshBroadcast()
    }

    private fun displayProducts(items: List<OrderItem>) {
        // 调试日志
        Log.d("OrderDetailActivity", "displayProducts: items.size=${items.size}")
        items.forEachIndexed { index, item ->
            Log.d("OrderDetailActivity", "displayProducts[$index]: productName=${item.productName}, productId=${item.productId}")
        }

        productsRecycler.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount(): Int = items.size

            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val v = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_order_detail_product, parent, false)
                return ProductVH(v)
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val item = items[position]
                Log.d("OrderDetailActivity", "onBindViewHolder[$position]: productName=${item.productName}")
                (holder as ProductVH).bind(item)
            }

            inner class ProductVH(view: View) : RecyclerView.ViewHolder(view) {
                private val imageView: ImageView = view.findViewById(R.id.productImage)
                private val nameTv: TextView = view.findViewById(R.id.productName)
                private val specTv: TextView = view.findViewById(R.id.productSpec)
                private val priceTv: TextView = view.findViewById(R.id.productPrice)
                private val qtyTv: TextView = view.findViewById(R.id.productQty)
                private val refundStatusTv: TextView = view.findViewById(R.id.productRefundStatus)
                private val logisticsInfoTv: TextView = view.findViewById(R.id.productLogisticsInfo)
                private val actionContainer: LinearLayout = view.findViewById(R.id.productActionContainer)
                private val confirmBtn: TextView = view.findViewById(R.id.productConfirmBtn)
                private val reviewBtn: TextView = view.findViewById(R.id.productReviewBtn)
                private val reviewedTag: TextView = view.findViewById(R.id.productReviewedTag)

                fun bind(item: OrderItem) {
                    Log.d("OrderDetailActivity", "bind: productName=${item.productName}, productId=${item.productId}, position=${adapterPosition}")
                    // 商品图片
                    if (!item.productImageUrl.isNullOrEmpty()) {
                        ImageLoader.loadImage(itemView.context, item.productImageUrl, imageView)
                    } else {
                        imageView.setImageResource(R.drawable.bg_image_placeholder)
                    }

                    // 商品信息
                    nameTv.text = item.productName ?: "商品"
                    specTv.text = item.skuAttrs?.takeIf { it.isNotBlank() } ?: "默认规格"
                    priceTv.text = "¥${item.unitPrice}"
                    qtyTv.text = "×${item.quantity}"

                    // 显示退款状态
                    val refundStatus = item.refundStatus?.uppercase() ?: "NONE"
                    if (refundStatus != "NONE") {
                        val refundText = when (refundStatus) {
                            "REQUESTED" -> "退款申请中"
                            "APPROVED" -> "已同意退款"
                            "REFUNDED" -> "已退款"
                            "REJECTED" -> "退款被拒绝"
                            else -> refundStatus
                        }
                        refundStatusTv.text = refundText
                        refundStatusTv.visibility = View.VISIBLE

                        // 根据退款状态设置颜色
                        try {
                            when (refundStatus) {
                                "REQUESTED" -> refundStatusTv.setTextColor(Color.parseColor("#FFFFA500"))  // 橙色
                                "APPROVED", "REFUNDED" -> refundStatusTv.setTextColor(Color.parseColor("#FF4CAF50"))  // 绿色
                                "REJECTED" -> refundStatusTv.setTextColor(Color.parseColor("#FFF44336"))  // 红色
                            }
                        } catch (_: Exception) {}
                    } else {
                        refundStatusTv.visibility = View.GONE
                    }

                    // 显示物流信息（已发货/已送达/已收货后显示，点击可复制）
                    val shippingStatus = item.shippingStatus?.uppercase() ?: "PENDING"
                    if (shippingStatus in setOf("SHIPPED", "DELIVERED", "RECEIVED") && !item.trackingNumber.isNullOrBlank()) {
                        val logisticsText = buildString {
                            if (!item.trackingCompany.isNullOrBlank()) {
                                append(item.trackingCompany)
                            }
                            append(item.trackingNumber)
                        }
                        logisticsInfoTv.text = logisticsText
                        logisticsInfoTv.visibility = View.VISIBLE
                        logisticsInfoTv.setOnClickListener {
                            val clipboard = itemView.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("运单号", item.trackingNumber)
                            clipboard.setPrimaryClip(clip)
                            UnifiedToast.showSuccessCenter(itemView.context, "运单号已复制", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        logisticsInfoTv.visibility = View.GONE
                        logisticsInfoTv.setOnClickListener(null)
                    }

                    // 显示操作按钮（根据商品状态）
                    showActionButtons(item, shippingStatus)
                }

                private fun showActionButtons(item: OrderItem, shippingStatus: String) {
                    // 获取退款状态
                    val refundStatus = item.refundStatus?.uppercase() ?: "NONE"
                    val isRefunding = refundStatus != "NONE" && refundStatus != "REJECTED"

                    // 判断商品是否可以操作
                    // 确认收货：商品状态为"已送达"时显示
                    val canConfirm = !isRefunding && shippingStatus == "DELIVERED"
                    // 评价：只有点击确认收货后（状态变为"已收货"）才能评价
                    val canReview = !isRefunding && shippingStatus == "RECEIVED" && !item.reviewed
                    val isReviewed = !isRefunding && shippingStatus == "RECEIVED" && item.reviewed

                    // 显示/隐藏按钮
                    confirmBtn.visibility = if (canConfirm) View.VISIBLE else View.GONE
                    reviewBtn.visibility = if (canReview) View.VISIBLE else View.GONE
                    reviewedTag.visibility = if (isReviewed) View.VISIBLE else View.GONE

                    // 设置确认收货按钮点击事件
                    if (canConfirm) {
                        confirmBtn.setOnClickListener {
                            confirmReceiveItem(item.id)
                        }
                    } else {
                        confirmBtn.setOnClickListener(null)
                    }

                    // 设置评价按钮点击事件
                    if (canReview) {
                        reviewBtn.setOnClickListener {
                            showReviewDialog(item)
                        }
                    } else {
                        reviewBtn.setOnClickListener(null)
                    }

                    // 设置已评价按钮点击事件（查看评价内容）
                    if (isReviewed) {
                        reviewedTag.setOnClickListener {
                            showReviewedDialog(item)
                        }
                    } else {
                        reviewedTag.setOnClickListener(null)
                    }
                }
            }
        }
    }

    /**
     * 显示已评价弹窗（查看评价内容，可修改或删除）
     */
    private fun showReviewedDialog(item: OrderItem) {
        val order = currentOrder ?: return

        // 先获取评价详情
        api.getProductReview(item.productId, order.id).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                val body = response.body()
                val code = body?.get("code") as? Number
                if (response.isSuccessful && code?.toInt() == 200) {
                    val reviewData = body.get("data") as? Map<String, Any>
                    if (reviewData != null) {
                        showReviewDetailDialog(item, reviewData)
                    } else {
                        UnifiedToast.showError(this@OrderDetailActivity, "评价数据加载失败", ColorTheme.DARK_TRANSPARENT)
                    }
                } else if (code?.toInt() == 404) {
                    // 评价不存在，提示用户
                    UnifiedToast.showError(this@OrderDetailActivity, "该商品暂无评价", ColorTheme.DARK_TRANSPARENT)
                } else {
                    val msg = body?.get("message") as? String ?: "获取评价失败"
                    UnifiedToast.showError(this@OrderDetailActivity, msg, ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                UnifiedToast.showError(this@OrderDetailActivity, "网络请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 显示评价详情弹窗（包含修改和删除选项）
     */
    private fun showReviewDetailDialog(item: OrderItem, reviewData: Map<String, Any>) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_review_detail, null)
        val contentTv = dialogView.findViewById<TextView>(R.id.reviewDetailContent)
        val modifyBtn = dialogView.findViewById<TextView>(R.id.reviewModifyBtn)
        val deleteBtn = dialogView.findViewById<TextView>(R.id.reviewDeleteBtn)
        val closeBtn = dialogView.findViewById<View>(R.id.reviewDetailCloseBtn)

        // 获取星星ImageView列表
        val stars = listOf(
            dialogView.findViewById<ImageView>(R.id.star1),
            dialogView.findViewById<ImageView>(R.id.star2),
            dialogView.findViewById<ImageView>(R.id.star3),
            dialogView.findViewById<ImageView>(R.id.star4),
            dialogView.findViewById<ImageView>(R.id.star5)
        )

        val rating = (reviewData["rating"] as? Number)?.toInt() ?: 0
        val content = reviewData["content"] as? String ?: ""
        val reviewId = (reviewData["id"] as? Number)?.toLong() ?: return

        // 根据评分设置星星显示
        for (i in stars.indices) {
            stars[i].setImageResource(if (i < rating) R.drawable.ic_star_filled else R.drawable.ic_star_empty)
        }

        contentTv.text = content.ifEmpty { "未填写评价内容" }

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()

        closeBtn.setOnClickListener { dialog.dismiss() }

        modifyBtn.setOnClickListener {
            dialog.dismiss()
            val reviewId = (reviewData["id"] as? Number)?.toLong() ?: return@setOnClickListener
            showModifyReviewDialog(item, reviewId, reviewData)
        }

        deleteBtn.setOnClickListener {
            dialog.dismiss()
            showDeleteConfirmDialog(item, reviewId)
        }

        dialog.show()
    }

    /**
     * 显示修改评价弹窗
     */
    private fun showModifyReviewDialog(item: OrderItem, reviewId: Long, reviewData: Map<String, Any>) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_review, null)
        val dialog = android.app.AlertDialog.Builder(this).create()

        // 修改标题为"修改评价"
        val titleView = dialogView.findViewById<TextView>(R.id.reviewDialogTitle)
        titleView?.text = "修改评价"

        // 修改提交按钮文字为"保存"
        val submitBtnText = dialogView.findViewById<TextView>(R.id.reviewSubmitBtn)
        submitBtnText?.text = "保存"

        // 获取星星组件
        val stars = listOf(
            dialogView.findViewById<ImageView>(R.id.star1),
            dialogView.findViewById<ImageView>(R.id.star2),
            dialogView.findViewById<ImageView>(R.id.star3),
            dialogView.findViewById<ImageView>(R.id.star4),
            dialogView.findViewById<ImageView>(R.id.star5)
        )
        val ratingText = dialogView.findViewById<android.widget.TextView>(R.id.ratingText)
        val contentEt = dialogView.findViewById<android.widget.EditText>(R.id.reviewContent)
        val submitBtn = dialogView.findViewById<View>(R.id.reviewSubmitBtn)
        val cancelBtn = dialogView.findViewById<View>(R.id.reviewCancelBtn)

        val currentRatingValue = (reviewData["rating"] as? Number)?.toInt() ?: 5
        val currentContent = reviewData["content"] as? String ?: ""

        // 评分解释文案
        val ratingDescriptions = mapOf(
            1 to "非常差",
            2 to "差",
            3 to "一般",
            4 to "满意",
            5 to "非常满意"
        )

        // 更新星星显示
        fun updateStars(rating: Int) {
            stars.forEachIndexed { index, imageView ->
                imageView.setImageResource(if (index < rating) R.drawable.ic_star_filled else R.drawable.ic_star_empty)
            }
            ratingText.text = "(${ratingDescriptions[rating]})"
        }

        // 初始化显示当前评分
        updateStars(currentRatingValue)
        contentEt.setText(currentContent)

        // 当前评分
        var currentRating = currentRatingValue

        // 为每个星星添加点击事件
        stars.forEachIndexed { index, imageView ->
            imageView.setOnClickListener {
                updateStars(index + 1)
                currentRating = index + 1
            }
        }

        dialog.setView(dialogView)

        cancelBtn.setOnClickListener { dialog.dismiss() }

        submitBtn.setOnClickListener {
            val rating = currentRating
            val content = contentEt.text.toString().trim()

            if (content.isEmpty()) {
                UnifiedToast.showError(this, "请输入评价内容", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            dialog.dismiss()
            submitModifyReview(item, reviewId, rating, content)
        }

        dialog.show()
    }

    /**
     * 提交修改评价
     */
    private fun submitModifyReview(item: OrderItem, reviewId: Long, rating: Int, content: String) {
        if (reviewId == 0L) {
            // 需要先获取reviewId
            api.getProductReview(item.productId, currentOrder?.id ?: 0).enqueue(object : retrofit2.Callback<Map<String, Any>> {
                override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                    if (response.isSuccessful && response.body()?.get("code") == 200) {
                        val data = response.body()?.get("data") as? Map<String, Any>
                        val rId = (data?.get("id") as? Number)?.toLong() ?: 0L
                        if (rId > 0) {
                            doUpdateReview(rId, rating, content)
                        } else {
                            UnifiedToast.showError(this@OrderDetailActivity, "找不到评价ID", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        UnifiedToast.showError(this@OrderDetailActivity, "获取评价失败", ColorTheme.DARK_TRANSPARENT)
                    }
                }

                override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                    UnifiedToast.showError(this@OrderDetailActivity, "网络请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
                }
            })
        } else {
            doUpdateReview(reviewId, rating, content)
        }
    }

    private fun doUpdateReview(reviewId: Long, rating: Int, content: String) {
        val req = UpdateReviewRequest(rating = rating, content = content)
        api.updateReview(reviewId, req).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                val body = response.body()
                val code = body?.get("code") as? Number
                android.util.Log.d("OrderDetailActivity", "doUpdateReview response: isSuccessful=${response.isSuccessful}, code=$code, body=$body")
                
                if (response.isSuccessful && code?.toInt() == 200) {
                    // 延迟显示成功提示，确保弹窗已关闭
                    Handler(mainLooper).postDelayed({
                        showDarkCenterToast("修改成功")
                    }, 300)
                    // 刷新订单详情
                    loadOrderDetail()
                } else {
                    val msg = body?.get("message") as? String ?: "修改评价失败"
                    android.util.Log.e("OrderDetailActivity", "doUpdateReview 失败: msg=$msg")
                    UnifiedToast.showError(this@OrderDetailActivity, msg, ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                UnifiedToast.showError(this@OrderDetailActivity, "网络请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 显示深色透明居中提示
     */
    private fun showDarkCenterToast(message: String) {
        try {
            val toastView = this.layoutInflater.inflate(R.layout.toast_center, null)
            val tv = toastView.findViewById<TextView>(R.id.tvToastMessage)
            tv.text = message
            
            val toast = Toast(this)
            toast.view = toastView
            toast.duration = Toast.LENGTH_SHORT
            toast.setGravity(Gravity.CENTER, 0, 0)
            toast.show()
            android.util.Log.d("OrderDetailActivity", "showDarkCenterToast: 使用自定义布局显示成功")
        } catch (e: Exception) {
            android.util.Log.e("OrderDetailActivity", "showDarkCenterToast 异常: ${e.message}")
            // 使用系统 Toast 作为 fallback
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 显示删除确认弹窗
     */
    private fun showDeleteConfirmDialog(item: OrderItem, reviewId: Long) {
        AlertDialog.Builder(this)
            .setTitle("删除评价")
            .setMessage("确定要删除这条评价吗？删除后可以重新评价。")
            .setPositiveButton("确定") { _, _ ->
                deleteReview(item, reviewId)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /**
     * 删除评价
     */
    private fun deleteReview(item: OrderItem, reviewId: Long) {
        api.deleteReview(reviewId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful && response.body()?.get("code") == 200) {
                    UnifiedToast.showSuccessCenter(this@OrderDetailActivity, "删除评价成功", ColorTheme.DARK_TRANSPARENT)
                    // 刷新订单详情
                    loadOrderDetail()
                } else {
                    val msg = response.body()?.get("message") as? String ?: "删除评价失败"
                    UnifiedToast.showError(this@OrderDetailActivity, msg, ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                UnifiedToast.showError(this@OrderDetailActivity, "网络请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 显示取消订单确认对话框
     */
    private fun showCancelOrderDialog() {
        val order = currentOrder ?: return

        val dialogView = layoutInflater.inflate(R.layout.dialog_cancel_order, null)
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this, R.style.DialogLightTheme)
            .setView(dialogView)
            .create()

        dialogView.findViewById<TextView>(R.id.dialogCancelBtn).setOnClickListener {
            dialog.dismiss()
        }

        dialogView.findViewById<TextView>(R.id.dialogConfirmBtn).setOnClickListener {
            dialog.dismiss()
            cancelOrder(order.id)
        }

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    /**
     * 取消订单
     * 1. 更新订单状态为 CANCELLED
     * 2. 恢复优惠券
     * 3. 刷新订单详情
     */
    private fun cancelOrder(orderId: Long) {
        Log.d("OrderDetailActivity", "开始取消订单，orderId=$orderId")

        // 第一步：更新订单状态为 CANCELLED
        api.updateOrderStatus(orderId, "CANCELLED").enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    Log.d("OrderDetailActivity", "订单状态更新成功，orderId=$orderId")
                    showDarkCenterToast("订单已取消")
                    // 第二步：恢复优惠券
                    cancelOrderRestoreCoupon(orderId)
                } else {
                    Log.e("OrderDetailActivity", "订单状态更新失败，orderId=$orderId, code=${response.code()}")
                    UnifiedToast.showError(this@OrderDetailActivity, "取消订单失败", ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                Log.e("OrderDetailActivity", "订单状态更新网络请求失败，orderId=$orderId, error=${t.message}")
                UnifiedToast.showError(this@OrderDetailActivity, "网络错误：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 取消订单后恢复优惠券
     */
    private fun cancelOrderRestoreCoupon(orderId: Long) {
        api.restoreCoupon(orderId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    val body = response.body()
                    val couponRestored = (body?.get("couponRestored") as? Number)?.toInt() ?: 0
                    Log.d("OrderDetailActivity", "优惠券恢复完成，orderId=$orderId, couponRestored=$couponRestored")
                } else {
                    Log.e("OrderDetailActivity", "优惠券恢复失败，orderId=$orderId, code=${response.code()}")
                }
                // 无论优惠券恢复成功与否，都刷新订单详情并发送广播
                refreshOrderDetailAndSendBroadcast()
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                Log.e("OrderDetailActivity", "优惠券恢复网络请求失败，orderId=$orderId, error=${t.message}")
                refreshOrderDetailAndSendBroadcast()
            }
        })
    }

    /**
     * 刷新订单详情并发送广播
     */
    private fun refreshOrderDetailAndSendBroadcast() {
        loadOrderDetail()
        LocalBroadcastManager.getInstance(this@OrderDetailActivity)
            .sendBroadcast(Intent(ACTION_ORDER_REFRESH))
    }

    private fun payOrder() {
        val order = currentOrder ?: run {
            UnifiedToast.showError(this, "订单信息加载中，请稍候", ColorTheme.DARK_TRANSPARENT)
            return
        }

        Log.d("OrderDetailActivity", "payOrder: orderId=${order.id}, orderNo=${order.orderNo}, paymentMethod=${order.paymentMethod}, totalAmount=${order.totalAmount}, shippingFee=${order.shippingFee}")

        // 先检查订单的实际后端状态（使用和订单列表页面相同的逻辑）
        checkOrderStatusBeforePay(order)
    }

    /**
     * 支付前检查订单状态（使用后端返回的 displayStatus）
     * 与订单列表页面保持一致的异常处理逻辑
     */
    private fun checkOrderStatusBeforePay(order: Order) {
        api.getOrderDetailWithCalculatedStatus(order.id).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        if (body != null) {
                            val displayStatus = body["displayStatus"] as? String
                            val currentStatus = body["status"] as? String

                            Log.d("OrderDetailActivity", "检查订单状态: displayStatus=$displayStatus, currentStatus=$currentStatus")

                            // 检查是否已支付（PENDING_SHIPPED 或 PENDING_SHIPPING）
                            val isAlreadyPaid = displayStatus in listOf("PENDING_SHIPPED", "PENDING_SHIPPING")
                                || currentStatus in listOf("PENDING_SHIPPED", "PENDING_SHIPPING")

                            if (isAlreadyPaid) {
                                // 订单已支付，提示用户
                                UnifiedToast.showCenter(this@OrderDetailActivity, "订单已支付，请刷新查看", ColorTheme.DARK_TRANSPARENT)
                                // 刷新订单详情以更新UI
                                loadOrderDetail()
                            } else {
                                // 订单未支付，继续正常支付流程
                                proceedWithPayment(order)
                            }
                        } else {
                            // 无法获取状态，按正常流程处理
                            proceedWithPayment(order)
                        }
                    } catch (e: Exception) {
                        Log.e("OrderDetailActivity", "解析订单状态失败", e)
                        proceedWithPayment(order)
                    }
                } else {
                    Log.e("OrderDetailActivity", "检查订单状态失败: ${response.code()}")
                    proceedWithPayment(order)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                Log.e("OrderDetailActivity", "检查订单状态网络请求失败", t)
                proceedWithPayment(order)
            }
        })
    }

    /**
     * 继续执行支付流程
     */
    private fun proceedWithPayment(order: Order) {
        // 如果订单正在处理中，先检查状态
        if (PaymentManager.isOrderPending(order.id)) {
            PaymentManager.checkAndClearPaidOrder(this, order.id) { isPaid ->
                if (isPaid) {
                    UnifiedToast.showCenter(this, "订单已支付，请刷新查看", ColorTheme.DARK_TRANSPARENT)
                } else {
                    // 清理状态后重新发起支付
                    doPayOrder(order)
                }
            }
        } else {
            doPayOrder(order)
        }
    }

    private fun doPayOrder(order: Order) {
        // 使用统一的支付管理器发起支付
        PaymentManager.pay(this, order, object : PaymentManager.PaymentCallback {
            override fun onPaymentSuccess(orderId: Long, orderNo: String) {
                Log.d("OrderDetailActivity", "支付成功回调，刷新订单详情...")
                // 支付成功，刷新订单详情
                loadOrderDetail()
            }

            override fun onPaymentPending(orderId: Long, orderNo: String) {
                // 用户取消支付，显示提示
                UnifiedToast.showCenter(this@OrderDetailActivity, "已取消支付，订单仍可支付", ColorTheme.DARK_TRANSPARENT)
            }

            override fun onPaymentFailed(orderId: Long, orderNo: String, errorMessage: String) {
                // 支付失败
            }

            override fun onPaymentError(orderId: Long, error: String) {
                // 支付异常
            }

            override fun onPaymentOrderExists(orderId: Long, orderNo: String, tradeNo: String) {
                // 订单已存在于支付宝，提示用户
                UnifiedToast.showCenter(this@OrderDetailActivity,
                    "订单支付处理中，请稍后刷新查看",
                    ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 单个商品确认收货
     */
    private fun confirmReceiveItem(itemId: Long) {
        api.confirmReceiveItem(orderId, itemId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    UnifiedToast.showSuccessCenter(this@OrderDetailActivity, "确认收货成功", ColorTheme.DARK_TRANSPARENT)
                    loadOrderDetail() // 重新加载订单详情
                    sendOrderRefreshBroadcast()
                } else {
                    val errorMsg = try {
                        val body = response.errorBody()?.string()
                        val errorMap = Gson().fromJson(body, Map::class.java)
                        errorMap["message"]?.toString() ?: "确认收货失败"
                    } catch (e: Exception) {
                        "确认收货失败：${response.code()}"
                    }
                    UnifiedToast.showError(this@OrderDetailActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                UnifiedToast.showError(this@OrderDetailActivity, "请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 显示评价弹窗
     */
    private fun showReviewDialog(item: OrderItem) {
        val context = this
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_review, null)
        val dialog = android.app.AlertDialog.Builder(context).create()

        // 获取星星组件
        val starContainer = dialogView.findViewById<LinearLayout>(R.id.starRatingContainer)
        val stars = listOf(
            dialogView.findViewById<ImageView>(R.id.star1),
            dialogView.findViewById<ImageView>(R.id.star2),
            dialogView.findViewById<ImageView>(R.id.star3),
            dialogView.findViewById<ImageView>(R.id.star4),
            dialogView.findViewById<ImageView>(R.id.star5)
        )
        val ratingText = dialogView.findViewById<android.widget.TextView>(R.id.ratingText)
        val contentEt = dialogView.findViewById<android.widget.EditText>(R.id.reviewContent)
        val submitBtn = dialogView.findViewById<View>(R.id.reviewSubmitBtn)
        val cancelBtn = dialogView.findViewById<View>(R.id.reviewCancelBtn)

        // 评分解释文案
        val ratingDescriptions = mapOf(
            1 to "非常差",
            2 to "差",
            3 to "一般",
            4 to "满意",
            5 to "非常满意"
        )

        // 当前评分，默认为5星
        var currentRating = 5

        // 更新星星显示
        fun updateStars(rating: Int) {
            stars.forEachIndexed { index, imageView ->
                imageView.setImageResource(if (index < rating) R.drawable.ic_star_filled else R.drawable.ic_star_empty)
            }
            ratingText.text = "(${ratingDescriptions[rating]})"
            currentRating = rating
        }

        // 初始化显示5星
        updateStars(5)

        // 为每个星星添加点击事件
        stars.forEachIndexed { index, imageView ->
            imageView.setOnClickListener {
                updateStars(index + 1)
            }
        }

        dialog.setView(dialogView)
        dialog.show()

        submitBtn.setOnClickListener {
            val rating = currentRating
            val content = contentEt.text.toString().trim()

            if (content.isEmpty()) {
                UnifiedToast.showError(context, "请输入评价内容", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            submitReview(item, rating, content, dialog)
        }

        cancelBtn.setOnClickListener {
            dialog.dismiss()
        }
    }

    /**
     * 提交评价
     */
    private fun submitReview(item: OrderItem, rating: Int, content: String, dialog: android.app.AlertDialog) {
        val userId = getCurrentUserId()
        if (userId <= 0) {
            UnifiedToast.showError(this, "请先登录", ColorTheme.DARK_TRANSPARENT)
            return
        }

        val request = CreateReviewRequest(
            userId = userId,
            orderId = orderId,
            rating = rating,
            content = content
        )

        api.createReview(item.productId, request).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    dialog.dismiss()
                    UnifiedToast.showSuccessCenter(this@OrderDetailActivity, "评价成功", ColorTheme.DARK_TRANSPARENT)
                    loadOrderDetail() // 重新加载订单详情
                } else {
                    val errorMsg = try {
                        val body = response.errorBody()?.string()
                        val errorMap = Gson().fromJson(body, Map::class.java)
                        errorMap["message"]?.toString() ?: "评价失败"
                    } catch (e: Exception) {
                        "评价失败：${response.code()}"
                    }
                    UnifiedToast.showError(this@OrderDetailActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                UnifiedToast.showError(this@OrderDetailActivity, "请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 获取当前用户ID
     */
    private fun getCurrentUserId(): Long {
        val prefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        return prefs.getLong("user_id", 0L)
    }

    /**
     * 发送购物车刷新广播
     */
    private fun sendCartRefreshBroadcast(reason: String) {
        try {
            val intent = Intent(ACTION_CART_REFRESH).apply {
                putExtra(EXTRA_REFRESH_REASON, reason)
                setPackage(packageName) // 只发送给本应用
            }
            sendBroadcast(intent)
            Log.d("OrderDetailActivity", "已发送购物车刷新广播: reason=$reason")
        } catch (e: Exception) {
            Log.e("OrderDetailActivity", "发送购物车刷新广播失败", e)
        }
    }

    /**
     * 发送订单列表刷新广播
     */
    private fun sendOrderRefreshBroadcast() {
        try {
            val intent = Intent(ACTION_ORDER_REFRESH)
            LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
            Log.d("OrderDetailActivity", "已发送订单列表刷新广播")
        } catch (e: Exception) {
            Log.e("OrderDetailActivity", "发送订单列表刷新广播失败", e)
        }
    }

    /**
     * 申请退款
     */
    private fun applyForRefund() {
        val order = currentOrder ?: run {
            UnifiedToast.showError(this, "订单信息加载中，请稍候", ColorTheme.DARK_TRANSPARENT)
            return
        }

        val gson = Gson()
        val itemsJson = gson.toJson(order.items ?: emptyList<OrderItem>())

        val intent = Intent(this, RefundApplyActivity::class.java).apply {
            putExtra(RefundApplyActivity.EXTRA_ORDER_ID, order.id)
            putExtra(RefundApplyActivity.EXTRA_ORDER_NO, order.orderNo)
            putExtra(RefundApplyActivity.EXTRA_ORDER_AMOUNT, order.totalAmount)
            putExtra(RefundApplyActivity.EXTRA_ORDER_ITEMS, itemsJson)
        }
        startActivity(intent)
    }

    /**
     * 查看退款状态
     */
    private fun viewRefundStatus() {
        val order = currentOrder ?: run {
            UnifiedToast.showError(this, "订单信息加载中，请稍候", ColorTheme.DARK_TRANSPARENT)
            return
        }

        val intent = Intent(this, RefundStatusActivity::class.java).apply {
            putExtra(RefundStatusActivity.EXTRA_ORDER_ID, order.id)
        }
        startActivity(intent)
    }

    /**
     * 检查订单是否有退款申请
     * 如果有退款申请但还有商品可以申请退款，则同时显示两个按钮
     */
    private fun checkRefundStatus() {
        if (orderId <= 0L) return

        val order = currentOrder ?: return

        // 获取订单状态
        val orderStatus = OrderStatus.fromValue(order.status)

        // 已过期/已取消状态不允许申请退款，直接隐藏退款按钮
        if (orderStatus == OrderStatus.PENDING || orderStatus == OrderStatus.EXPIRED || order.status == "EXPIRED" || orderStatus == OrderStatus.CANCELLED) {
            refundBtn.visibility = View.GONE
            refundStatusBtn.visibility = View.GONE
            return
        }

        // 检查是否有可退款的商品（refundStatus == "NONE" 且未确认收货）
        val availableRefundItems = currentOrder?.items?.filter {
            it.refundStatus == "NONE" && it.shippingStatus != "RECEIVED"
        } ?: emptyList()
        val hasAvailableRefund = availableRefundItems.isNotEmpty()

        // 添加调试日志
        Log.d("OrderDetailActivity", "checkRefundStatus: orderStatus=$orderStatus, hasAvailableRefund=$hasAvailableRefund")
        Log.d("OrderDetailActivity", "checkRefundStatus: items count=${currentOrder?.items?.size}")
        currentOrder?.items?.forEachIndexed { index, item ->
            Log.d("OrderDetailActivity", "checkRefundStatus: item[$index] refundStatus=${item.refundStatus}")
        }

        api.getRefundStatus(orderId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        if (body != null) {
                            val hasRefund = body["hasRefundRequest"] as? Boolean ?: false
                            if (hasRefund) {
                                // 有退款申请，显示查看退款状态按钮
                                refundStatusBtn.visibility = View.VISIBLE
                                // 如果还有商品可以申请退款，则显示申请退款按钮
                                refundBtn.visibility = if (hasAvailableRefund) View.VISIBLE else View.GONE
                            } else {
                                // 没有退款申请
                                refundStatusBtn.visibility = View.GONE
                                // 根据是否有可退款商品决定是否显示申请退款按钮
                                refundBtn.visibility = if (hasAvailableRefund) View.VISIBLE else View.GONE
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                Log.e("OrderDetailActivity", "检查退款状态失败: ${t.message}")
            }
        })
    }

    override fun onResume() {
        super.onResume()
        // 重新加载订单详情和退款状态
        if (orderId > 0L) {
            loadOrderDetail()
        }
    }

    override fun onPause() {
        super.onPause()
        // 停止倒计时，节省资源
        stopCountdown()
    }

    override fun onDestroy() {
        super.onDestroy()
        // 确保停止倒计时
        stopCountdown()
    }

    private fun showLoading() {
        loadingView.visibility = View.VISIBLE
        contentView.visibility = View.GONE
        emptyView.visibility = View.GONE
    }

    private fun showContent() {
        loadingView.visibility = View.GONE
        contentView.visibility = View.VISIBLE
        emptyView.visibility = View.GONE
    }

    private fun showEmptyState() {
        loadingView.visibility = View.GONE
        contentView.visibility = View.GONE
        emptyView.visibility = View.VISIBLE
    }

    private fun hideLoading() {
        loadingView.visibility = View.GONE
    }

    /**
     * 计算订单详情页的显示状态
     * 核心逻辑：只有当所有商品都在退款中时，才显示退款状态
     * 部分退款时保持原始订单状态，用户可继续操作（发货、确认收货等）
     */
    private fun calculateDetailDisplayStatus(order: Order, originalStatus: OrderStatus): String {
        // 如果原始状态不是退款相关，直接返回原状态
        if (originalStatus != OrderStatus.REFUND_PENDING) {
            return originalStatus.value
        }

        // 获取所有订单项
        val allItems = order.items ?: emptyList()
        if (allItems.isEmpty()) {
            return originalStatus.value
        }

        // 检查各状态的商品数量
        val refundingItems = allItems.filter {
            it.refundStatus in listOf("REQUESTED", "APPROVED", "REFUNDED")
        }
        val nonRefundItems = allItems.filter {
            it.refundStatus == "NONE"
        }

        // 如果有商品没有申请退款，保持原始订单状态
        if (nonRefundItems.isNotEmpty()) {
            // 部分退款场景：保持原始状态，显示"退款中"提示
            // 返回原始状态，让用户可以继续操作
            return originalStatus.value
        }

        // 所有商品都在退款中，根据退款进度显示状态
        val approvedCount = allItems.count {
            it.refundStatus in listOf("APPROVED", "REFUNDED")
        }
        val rejectedCount = allItems.count {
            it.refundStatus == "REJECTED"
        }
        val pendingCount = allItems.count {
            it.refundStatus == "REQUESTED"
        }

        return when {
            pendingCount > 0 -> "REFUND_PENDING"  // 还有待处理
            approvedCount > 0 && rejectedCount > 0 -> "PARTIAL_REFUND_COMPLETED"  // 部分同意部分拒绝
            approvedCount > 0 -> "REFUNDED"  // 全部同意
            rejectedCount > 0 -> "REFUND_REJECTED"  // 全部拒绝
            else -> originalStatus.value
        }
    }

    /**
     * 获取订单的退款摘要信息
     * 用于在商品列表区域显示退款状态提示
     * 注意：只有当所有商品都在退款流程中时才显示提示
     */
    private fun getOrderRefundSummary(order: Order): Pair<String, Int> {
        val allItems = order.items ?: emptyList()
        if (allItems.isEmpty()) return Pair("", 0)

        val refundingItems = allItems.filter {
            it.refundStatus in listOf("REQUESTED", "APPROVED", "REFUNDED")
        }

        if (refundingItems.isEmpty()) return Pair("", 0)

        // 检查是否有商品从未申请过退款（refundStatus == "NONE"）
        // 如果有，则不显示退款提示，让商品各自显示自己的状态标签
        val nonRefundItems = allItems.filter { it.refundStatus == "NONE" }
        if (nonRefundItems.isNotEmpty()) {
            return Pair("", 0)
        }

        val totalCount = allItems.size
        val refundCount = refundingItems.size

        return Pair("商品退款中 ($refundCount/$totalCount)", refundCount)
    }
}
