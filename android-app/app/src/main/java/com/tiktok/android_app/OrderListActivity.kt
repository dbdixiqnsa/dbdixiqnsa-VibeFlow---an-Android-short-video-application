package com.tiktok.android_app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.tiktok.android_app.adapter.OrderAdapter
import com.tiktok.android_app.model.Order
import com.tiktok.android_app.model.OrderStatus
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * 订单列表页面
 * 显示用户的所有订单，支持按状态筛选
 */
class OrderListActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_STATUS = "extra_status"
        private const val PAGE_SIZE = 20

        // 订单列表刷新广播Action（与OrderDetailActivity中定义的一致）
        const val ACTION_ORDER_REFRESH = "com.tiktok.android_app.ORDER_REFRESH"
    }

    private lateinit var backBtn: ImageView
    private lateinit var titleTv: TextView
    private lateinit var tabAll: TextView
    private lateinit var tabPending: TextView
    private lateinit var tabPaid: TextView
    private lateinit var tabShipped: TextView
    private lateinit var tabDelivered: TextView
    private lateinit var tabCompleted: TextView
    private lateinit var tabCancelled: TextView
    private lateinit var tabExpired: TextView
    private lateinit var tabRefunded: TextView
    private lateinit var tabScrollView: HorizontalScrollView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyView: View
    private lateinit var loadingView: View

    private lateinit var adapter: OrderAdapter
    private val api by lazy { ApiClient.createService(MallApi::class.java) }

    private var currentPage = 1
    private var currentStatus: String? = null
    private var isLoading = false
    private var hasMoreData = true

    // 订单刷新广播接收器
    private val orderRefreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_ORDER_REFRESH) {
                Log.d("OrderListActivity", "收到订单刷新广播，刷新列表")
                loadOrders(refresh = true)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_order_list)

        // 注册订单刷新广播接收器
        val intentFilter = IntentFilter(ACTION_ORDER_REFRESH)
        LocalBroadcastManager.getInstance(this).registerReceiver(orderRefreshReceiver, intentFilter)

        // 设置状态栏图标为深色
        try {
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        initViews()
        setupRecyclerView()
        setupTabListeners()
        setupSwipeRefresh()

        // 获取传入的状态筛选参数
        currentStatus = intent.getStringExtra(EXTRA_STATUS)
        selectTabByStatus(currentStatus)

        // 加载订单数据
        loadOrders(refresh = true)
    }

    override fun onResume() {
        super.onResume()
        // 页面可见时启动倒计时
        adapter.startCountdowns()
    }

    override fun onPause() {
        super.onPause()
        // 页面不可见时停止倒计时节省资源
        adapter.stopAllCountdowns()
    }

    override fun onDestroy() {
        super.onDestroy()
        // 取消注册订单刷新广播接收器
        try {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(orderRefreshReceiver)
        } catch (_: Exception) {}
        adapter.stopAllCountdowns()
    }

    private fun initViews() {
        backBtn = findViewById(R.id.orderListBackBtn)
        titleTv = findViewById(R.id.orderListTitle)
        tabAll = findViewById(R.id.tabAll)
        tabPending = findViewById(R.id.tabPending)
        tabPaid = findViewById(R.id.tabPaid)
        tabShipped = findViewById(R.id.tabShipped)
        tabDelivered = findViewById(R.id.tabDelivered)
        tabCompleted = findViewById(R.id.tabCompleted)
        tabExpired = findViewById(R.id.tabExpired)
        tabRefunded = findViewById(R.id.tabRefunded)
        tabScrollView = findViewById(R.id.orderStatusTabScroll)
        tabCancelled = findViewById(R.id.tabCancelled)
        swipeRefresh = findViewById(R.id.orderSwipeRefresh)
        recyclerView = findViewById(R.id.orderRecycler)
        emptyView = findViewById(R.id.orderEmptyView)
        loadingView = findViewById(R.id.orderLoadingView)

        backBtn.setOnClickListener { finish() }
    }

    private fun setupRecyclerView() {
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = OrderAdapter(
            orders = mutableListOf(),
            onOrderClick = { order -> navigateToOrderDetail(order) },
            onPayClick = { order -> payOrder(order) },
            onConfirmClick = { order -> confirmReceive(order) },
            onDetailClick = { order -> navigateToOrderDetail(order) },
            onOrderExpired = {
                // 订单过期，刷新列表
                loadOrders(refresh = true)
            },
            api = api  // 传入 API 用于调用后端更新状态
        )
        recyclerView.adapter = adapter

        // 加载更多
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(rv, dx, dy)
                val layoutManager = rv.layoutManager as LinearLayoutManager
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val firstVisibleItemPosition = layoutManager.findFirstVisibleItemPosition()

                if (!isLoading && hasMoreData) {
                    if ((visibleItemCount + firstVisibleItemPosition) >= totalItemCount - 5
                        && firstVisibleItemPosition >= 0
                    ) {
                        loadMoreOrders()
                    }
                }
            }
        })
    }

    private fun setupTabListeners() {
        val tabs = listOf(tabAll, tabPending, tabPaid, tabShipped, tabDelivered, tabCompleted, tabCancelled, tabExpired, tabRefunded)

        tabs.forEachIndexed { index, tab ->
            tab.setOnClickListener {
                val status = when (index) {
                    0 -> null
                    1 -> "PENDING"
                    2 -> "PENDING_SHIPPED"
                    3 -> "SHIPPED"
                    4 -> "DELIVERED"
                    5 -> "COMPLETED"
                    6 -> "CANCELLED"
                    7 -> "EXPIRED"
                    8 -> "REFUNDED"
                    else -> null
                }
                selectTab(index)
                currentStatus = status
                loadOrders(refresh = true)
            }
        }
    }

    private fun setupSwipeRefresh() {
        swipeRefresh.setColorSchemeResources(
            android.R.color.holo_red_light,
            android.R.color.holo_orange_light
        )
        swipeRefresh.setOnRefreshListener {
            loadOrders(refresh = true)
        }
    }

    private fun selectTabByStatus(status: String?) {
        val index = when (status) {
            null -> 0
            "PENDING" -> 1
            "PENDING_SHIPPED" -> 2
            "SHIPPED" -> 3
            "DELIVERED" -> 4
            "COMPLETED" -> 5
            "CANCELLED" -> 6
            "EXPIRED" -> 7
            "REFUNDED" -> 8
            else -> 0
        }
        selectTab(index)
    }

    private fun selectTab(index: Int) {
        val tabs = listOf(tabAll, tabPending, tabPaid, tabShipped, tabDelivered, tabCompleted, tabCancelled, tabExpired, tabRefunded)

        tabs.forEachIndexed { i, tab ->
            if (i == index) {
                tab.setTextColor(Color.parseColor("#FF333333"))
                tab.paint.isFakeBoldText = true
            } else {
                tab.setTextColor(Color.parseColor("#FF999999"))
                tab.paint.isFakeBoldText = false
            }
        }
    }

    private fun loadOrders(refresh: Boolean) {
        if (isLoading) return

        isLoading = true
        if (refresh) {
            currentPage = 1
            hasMoreData = true
            if (adapter.itemCount == 0) {
                loadingView.visibility = View.VISIBLE
            }
        }

        val userId = getCurrentUserId()
        if (userId == null || userId == 0L) {
            showEmptyState()
            isLoading = false
            loadingView.visibility = View.GONE
            swipeRefresh.isRefreshing = false
            return
        }

        api.getUserOrders(userId, currentPage, PAGE_SIZE, currentStatus)
            .enqueue(object : Callback<Map<String, Any>> {
                override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                    isLoading = false
                    loadingView.visibility = View.GONE
                    swipeRefresh.isRefreshing = false

                    if (response.isSuccessful) {
                        try {
                            val body = response.body()
                            if (body != null) {
                                val orders = parseOrders(body)
                                if (refresh) {
                                    adapter.updateOrders(orders)
                                } else {
                                    adapter.addMoreOrders(orders)
                                }

                                hasMoreData = orders.size >= PAGE_SIZE
                                showContentOrEmpty(orders.isEmpty())

                                // 启动倒计时
                                adapter.startCountdowns()
                            }
                        } catch (e: Exception) {
                            UnifiedToast.showError(this@OrderListActivity, "解析订单数据失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        UnifiedToast.showError(this@OrderListActivity, "获取订单失败：${response.code()}", ColorTheme.DARK_TRANSPARENT)
                    }
                }

                override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                    isLoading = false
                    loadingView.visibility = View.GONE
                    swipeRefresh.isRefreshing = false
                    UnifiedToast.showError(this@OrderListActivity, "网络请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
                }
            })
    }

    private fun loadMoreOrders() {
        if (isLoading || !hasMoreData) return
        currentPage++
        loadOrders(refresh = false)
    }

    private fun parseOrders(body: Map<String, Any>): List<Order> {
        val orders = mutableListOf<Order>()

        try {
            val ordersList = body["orders"] as? List<Map<String, Any>> ?: return orders

            for (orderMap in ordersList) {
                val order = parseOrder(orderMap)
                orders.add(order)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return orders
    }

    private fun parseOrder(map: Map<String, Any>): Order {
        val items = mutableListOf<com.tiktok.android_app.model.OrderItem>()

        try {
            val itemsList = map["items"] as? List<Map<String, Any>>
            itemsList?.forEach { itemMap ->
                val item = com.tiktok.android_app.model.OrderItem(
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

        return Order(
            id = (map["id"] as? Number)?.toLong() ?: 0L,
            orderNo = map["orderNo"]?.toString() ?: "",
            userId = (map["userId"] as? Number)?.toLong() ?: 0L,
            totalAmount = map["totalAmount"]?.toString() ?: "0.00",
            paidAmount = map["paidAmount"]?.toString() ?: "0.00",
            status = map["status"]?.toString() ?: "PENDING",
            displayStatus = map["displayStatus"] as? String,  // 解析后端返回的计算后状态
            originalStatus = map["originalStatus"] as? String,  // 解析原始状态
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
            items = items
        )
    }

    private fun showContentOrEmpty(isEmpty: Boolean) {
        if (isEmpty) {
            recyclerView.visibility = View.GONE
            emptyView.visibility = View.VISIBLE
        } else {
            recyclerView.visibility = View.VISIBLE
            emptyView.visibility = View.GONE
        }
    }

    private fun showEmptyState() {
        adapter.updateOrders(emptyList())
        recyclerView.visibility = View.GONE
        emptyView.visibility = View.VISIBLE
    }

    private fun getCurrentUserId(): Long? {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val userIdStr = prefs.getString("user_id", "") ?: ""
        return userIdStr.toLongOrNull()
    }

    private fun navigateToOrderDetail(order: Order) {
        val intent = Intent(this, OrderDetailActivity::class.java).apply {
            putExtra(OrderDetailActivity.EXTRA_ORDER_ID, order.id)
            putExtra(OrderDetailActivity.EXTRA_ORDER_NO, order.orderNo)
        }
        startActivity(intent)
    }

    private fun payOrder(order: Order) {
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
                // 支付成功，刷新订单列表
                loadOrders(refresh = true)
            }

            override fun onPaymentPending(orderId: Long, orderNo: String) {
                // 用户取消支付，显示提示
                UnifiedToast.showCenter(this@OrderListActivity, "已取消支付，订单仍可支付", ColorTheme.DARK_TRANSPARENT)
            }

            override fun onPaymentFailed(orderId: Long, orderNo: String, errorMessage: String) {
                // 支付失败
            }

            override fun onPaymentError(orderId: Long, error: String) {
                // 支付异常
            }

            override fun onPaymentOrderExists(orderId: Long, orderNo: String, tradeNo: String) {
                // 订单已存在于支付宝，提示用户
                UnifiedToast.showCenter(this@OrderListActivity,
                    "订单支付处理中，请稍后刷新查看",
                    ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    private fun confirmReceive(order: Order) {
        api.confirmReceive(order.id).enqueue(object : Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    UnifiedToast.showSuccessCenter(this@OrderListActivity, "确认收货成功", ColorTheme.DARK_TRANSPARENT)
                    loadOrders(refresh = true)
                } else {
                    UnifiedToast.showError(this@OrderListActivity, "确认收货失败：${response.code()}", ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                UnifiedToast.showError(this@OrderListActivity, "请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }
}
