package com.tiktok.android_app

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.ImageLoader
import retrofit2.Call
import retrofit2.Response

/**
 * 退款详情页面 - 重新设计版本
 * 支持查看订单中每个商品的独立退款历史记录
 */
class RefundStatusActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ORDER_ID = "extra_order_id"
        const val EXTRA_REFUND_ID = "extra_refund_id"
    }

    // 视图组件
    private lateinit var backBtn: View
    private lateinit var loadingView: View
    private lateinit var scrollView: View
    private lateinit var contentView: View
    private lateinit var emptyView: View
    private lateinit var orderNoTv: TextView
    private lateinit var orderAmountTv: TextView
    private lateinit var refundItemsRecycler: RecyclerView
    private lateinit var refundHistoryRecycler: RecyclerView
    private lateinit var refundHistoryContainer: LinearLayout
    private lateinit var selectedItemHeader: LinearLayout
    private lateinit var selectedProductImage: ImageView
    private lateinit var selectedProductTitle: TextView
    private lateinit var selectedProductSpec: TextView
    private lateinit var refundHistoryLoadMore: TextView
    private lateinit var refundHistoryEmpty: TextView
    private lateinit var refundItemsHint: TextView
    private lateinit var refundHistoryLoading: ProgressBar

    private val api by lazy { ApiClient.createService(MallApi::class.java) }
    private var orderId: Long = 0L
    
    // 适配器
    private var refundItemsAdapter: RefundItemsAdapter? = null
    private var refundHistoryAdapter: RefundHistoryAdapter? = null
    
    // 选中状态
    private var selectedItemId: Long = -1L
    private var selectedRefundId: Long = -1L
    
    // 退款历史记录分页
    private var historyPage = 1
    private var historyHasMore = false
    private val historyPageSize = 5

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_refund_status)

        // 设置状态栏图标为深色
        try {
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        orderId = intent.getLongExtra(EXTRA_ORDER_ID, 0L)

        if (orderId <= 0L) {
            UnifiedToast.showError(this, "订单信息无效", ColorTheme.DARK_TRANSPARENT)
            finish()
            return
        }

        initViews()
        loadOrderRefundItems()
    }

    private fun initViews() {
        backBtn = findViewById(R.id.refundStatusBackBtn)
        loadingView = findViewById(R.id.refundStatusLoading)
        scrollView = findViewById(R.id.refundStatusScrollView)
        contentView = findViewById(R.id.refundStatusContent)
        emptyView = findViewById(R.id.refundStatusEmpty)
        orderNoTv = findViewById(R.id.orderNoTv)
        orderAmountTv = findViewById(R.id.orderAmountTv)
        refundItemsRecycler = findViewById(R.id.refundItemsRecycler)
        refundHistoryRecycler = findViewById(R.id.refundHistoryRecycler)
        refundHistoryContainer = findViewById(R.id.refundHistoryContainer)
        selectedItemHeader = findViewById(R.id.selectedItemHeader)
        selectedProductImage = findViewById(R.id.selectedProductImage)
        selectedProductTitle = findViewById(R.id.selectedProductTitle)
        selectedProductSpec = findViewById(R.id.selectedProductSpec)
        refundHistoryLoadMore = findViewById(R.id.refundHistoryLoadMore)
        refundHistoryEmpty = findViewById(R.id.refundHistoryEmpty)
        refundItemsHint = findViewById(R.id.refundItemsHint)
        refundHistoryLoading = findViewById(R.id.refundHistoryLoading)

        // 设置退款商品列表布局
        refundItemsRecycler.layoutManager = LinearLayoutManager(this)
        
        // 设置历史记录列表布局
        refundHistoryRecycler.layoutManager = LinearLayoutManager(this)

        // 返回按钮
        backBtn.setOnClickListener {
            finish()
        }

        // 加载更多按钮
        refundHistoryLoadMore.setOnClickListener {
            loadMoreHistory()
        }
    }

    /**
     * 加载订单中所有申请过退款的商品
     */
    private fun loadOrderRefundItems() {
        showLoading()

        // 同时获取订单详情以显示订单号和金额
        api.getOrderDetail(orderId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                if (response.isSuccessful) {
                    val body = response.body()
                    if (body != null) {
                        // 显示订单号
                        val orderNo = body["orderNo"] as? String ?: "--"
                        orderNoTv.text = orderNo

                        // 显示订单总金额
                        val totalAmount = body["totalAmount"] as? String
                            ?: (body["totalAmount"] as? Number)?.toString()
                            ?: "0.00"
                        try {
                            orderAmountTv.text = "¥${String.format("%.2f", totalAmount.toDoubleOrNull() ?: 0.0)}"
                        } catch (_: Exception) {
                            orderAmountTv.text = "¥$totalAmount"
                        }
                    }
                }
            }
            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {}
        })

        api.getOrderRefundItems(orderId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                hideLoading()

                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        if (body != null) {
                            val refundItems = body["refundItems"] as? List<Map<String, Any>>
                            val totalItems = (body["totalItems"] as? Number)?.toInt() ?: 0

                            if (refundItems != null && refundItems.isNotEmpty()) {
                                displayRefundItems(refundItems)
                                
                                // 默认选中第一个商品
                                if (refundItems.isNotEmpty()) {
                                    val firstItem = refundItems[0]
                                    val itemId = (firstItem["orderItemId"] as? Number)?.toLong() ?: 0L
                                    if (itemId > 0) {
                                        selectItem(itemId, refundItems)
                                    }
                                }
                            } else {
                                showEmpty()
                            }
                        } else {
                            showEmpty()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        UnifiedToast.showError(this@RefundStatusActivity, "解析数据失败", ColorTheme.DARK_TRANSPARENT)
                    }
                } else {
                    UnifiedToast.showError(this@RefundStatusActivity, "获取退款商品失败", ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                hideLoading()
                UnifiedToast.showError(this@RefundStatusActivity, "网络请求失败", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 显示退款商品列表
     */
    private fun displayRefundItems(items: List<Map<String, Any>>) {
        showContent()
        refundItemsAdapter = RefundItemsAdapter(items) { itemId, itemsList ->
            // 点击商品回调
            selectItem(itemId, itemsList)
        }
        refundItemsRecycler.adapter = refundItemsAdapter
    }

    /**
     * 选中商品并加载其退款历史
     */
    private fun selectItem(itemId: Long, items: List<Map<String, Any>>) {
        selectedItemId = itemId
        
        // 更新选中状态
        refundItemsAdapter?.setSelectedPosition(items.indexOfFirst { 
            (it["orderItemId"] as? Number)?.toLong() == itemId 
        })
        
        // 找到选中商品的信息
        val selectedItem = items.find { 
            (it["orderItemId"] as? Number)?.toLong() == itemId 
        }
        
        if (selectedItem != null) {
            // 更新顶部选中商品信息
            updateSelectedItemHeader(selectedItem)
            
            // 加载该商品的退款历史
            loadItemRefundHistory(itemId)
        }
    }

    /**
     * 更新顶部选中商品信息
     */
    private fun updateSelectedItemHeader(item: Map<String, Any>) {
        val title = item["productTitle"] as? String ?: "商品"
        val spec = item["skuAttrs"] as? String
        val image = item["productImage"] as? String
        
        selectedProductTitle.text = title
        selectedProductSpec.text = if (!spec.isNullOrBlank()) "规格：$spec" else "规格：默认"
        
        if (!image.isNullOrBlank()) {
            ImageLoader.loadImage(this, image, selectedProductImage)
        } else {
            selectedProductImage.setImageResource(R.drawable.bg_image_placeholder)
        }
    }

    /**
     * 加载指定商品的退款历史记录
     */
    private fun loadItemRefundHistory(itemId: Long) {
        historyPage = 1
        historyHasMore = false

        // 显示加载状态
        refundHistoryEmpty.visibility = View.GONE
        refundHistoryRecycler.visibility = View.GONE
        refundHistoryLoading.visibility = View.VISIBLE
        refundHistoryLoadMore.visibility = View.GONE

        // 清空现有数据
        refundHistoryAdapter?.clearData()

        api.getItemRefundHistory(orderId, itemId, historyPage, historyPageSize).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                refundHistoryLoading.visibility = View.GONE

                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        if (body != null) {
                            val historyList = body["historyList"] as? List<Map<String, Any>>
                            val totalCount = (body["totalCount"] as? Number)?.toInt() ?: 0
                            val totalPages = (body["totalPages"] as? Number)?.toInt() ?: 0

                            historyHasMore = historyPage < totalPages

                            if (historyList != null && historyList.isNotEmpty()) {
                                refundHistoryRecycler.visibility = View.VISIBLE
                                refundHistoryEmpty.visibility = View.GONE

                                refundHistoryAdapter = RefundHistoryAdapter(historyList.toMutableList())
                                refundHistoryRecycler.adapter = refundHistoryAdapter

                                updateLoadMoreButton(totalCount)
                            } else {
                                showHistoryEmpty()
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        showHistoryEmpty()
                    }
                } else {
                    showHistoryEmpty()
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                refundHistoryLoading.visibility = View.GONE
                showHistoryEmpty()
            }
        })
    }

    /**
     * 加载更多历史记录
     */
    private fun loadMoreHistory() {
        if (!historyHasMore || selectedItemId <= 0) return

        historyPage++
        refundHistoryLoadMore.text = "加载中..."
        refundHistoryLoadMore.isEnabled = false

        api.getItemRefundHistory(orderId, selectedItemId, historyPage, historyPageSize).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                refundHistoryLoadMore.isEnabled = true

                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        if (body != null) {
                            val historyList = body["historyList"] as? List<Map<String, Any>>
                            val totalCount = (body["totalCount"] as? Number)?.toInt() ?: 0
                            val totalPages = (body["totalPages"] as? Number)?.toInt() ?: 0

                            historyHasMore = historyPage < totalPages

                            if (historyList != null && historyList.isNotEmpty()) {
                                refundHistoryAdapter?.addData(historyList)
                                updateLoadMoreButton(totalCount)
                            } else {
                                historyHasMore = false
                                refundHistoryLoadMore.text = "已加载全部"
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        refundHistoryLoadMore.text = "加载失败，点击重试"
                        historyPage--
                    }
                } else {
                    refundHistoryLoadMore.text = "加载失败，点击重试"
                    historyPage--
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                refundHistoryLoadMore.isEnabled = true
                refundHistoryLoadMore.text = "加载失败，点击重试"
                historyPage--
            }
        })
    }

    /**
     * 更新加载更多按钮状态
     */
    private fun updateLoadMoreButton(totalCount: Int) {
        val loadedCount = historyPage * historyPageSize
        
        if (historyHasMore) {
            val remaining = totalCount - loadedCount
            refundHistoryLoadMore.text = "加载更多（还有${remaining}条）"
            refundHistoryLoadMore.visibility = View.VISIBLE
        } else if (loadedCount < totalCount) {
            // 还有未加载的数据
            refundHistoryLoadMore.text = "已加载全部"
            refundHistoryLoadMore.visibility = View.VISIBLE
        } else if (totalCount > historyPageSize) {
            // 全部加载完成且数据量大于单页
            refundHistoryLoadMore.text = "已加载全部"
            refundHistoryLoadMore.visibility = View.VISIBLE
        } else {
            // 数据量小于等于单页，隐藏按钮
            refundHistoryLoadMore.visibility = View.GONE
        }
    }

    /**
     * 显示历史记录为空的状态
     */
    private fun showHistoryEmpty() {
        refundHistoryRecycler.visibility = View.GONE
        refundHistoryEmpty.visibility = View.VISIBLE
        refundHistoryLoadMore.visibility = View.GONE
    }

    // ==================== 状态显示方法 ====================

    private fun showLoading() {
        loadingView.visibility = View.VISIBLE
        scrollView.visibility = View.GONE
        emptyView.visibility = View.GONE
    }

    private fun hideLoading() {
        loadingView.visibility = View.GONE
    }

    private fun showContent() {
        loadingView.visibility = View.GONE
        scrollView.visibility = View.VISIBLE
        emptyView.visibility = View.GONE
    }

    private fun showEmpty() {
        loadingView.visibility = View.GONE
        scrollView.visibility = View.GONE
        emptyView.visibility = View.VISIBLE
    }

    /**
     * dp转px
     */
    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    // ==================== 退款商品列表适配器 ====================

    inner class RefundItemsAdapter(
        private val items: List<Map<String, Any>>,
        private val onItemClick: (Long, List<Map<String, Any>>) -> Unit
    ) : RecyclerView.Adapter<RefundItemsAdapter.ViewHolder>() {

        private var selectedPosition = -1

        fun setSelectedPosition(position: Int) {
            val oldPosition = selectedPosition
            selectedPosition = position
            if (oldPosition >= 0) notifyItemChanged(oldPosition)
            if (selectedPosition >= 0) notifyItemChanged(selectedPosition)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_refund_product_new, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position], position == selectedPosition)
        }

        override fun getItemCount(): Int = items.size

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val container: LinearLayout = view.findViewById(R.id.refundItemContainer)
            private val imageView: ImageView = view.findViewById(R.id.refundProductImage)
            private val titleTv: TextView = view.findViewById(R.id.refundProductTitle)
            private val specTv: TextView = view.findViewById(R.id.refundProductSpec)
            private val priceTv: TextView = view.findViewById(R.id.refundProductPrice)
            private val quantityTv: TextView = view.findViewById(R.id.refundProductQuantity)
            private val statusTv: TextView = view.findViewById(R.id.refundItemStatus)
            private val refundCountText: TextView = view.findViewById(R.id.refundCountText)
            private val refundAmountText: TextView = view.findViewById(R.id.refundAmountText)
                private val totalRefundAmountText: TextView = view.findViewById(R.id.totalRefundAmountText)

            fun bind(item: Map<String, Any>, isSelected: Boolean) {
                val itemId = (item["orderItemId"] as? Number)?.toLong() ?: 0L
                val productTitle = item["productTitle"] as? String ?: "商品"
                val skuAttrs = item["skuAttrs"] as? String
                // 兼容多种价格字段名：unitPrice, price, subtotal
                val unitPriceStr = item["unitPrice"] ?: item["price"] ?: item["subtotal"] ?: "0.00"
                val unitPrice = when (unitPriceStr) {
                    is String -> unitPriceStr
                    is Number -> unitPriceStr.toString()
                    else -> "0.00"
                }
                val productImage = item["productImage"] as? String
                val latestStatus = item["latestStatus"] as? String ?: "PENDING"
                val refundCount = (item["refundCount"] as? Number)?.toInt() ?: 0
                val totalRefundAmount = when (val t = item["totalRefundAmount"]) {
                    is String -> t
                    is Number -> t.toString()
                    else -> "0.00"
                }
                val hasActiveRefund = item["hasActiveRefund"] as? Boolean ?: false
                val quantity = (item["quantity"] as? Number)?.toInt() ?: 1

                titleTv.text = productTitle
                specTv.text = if (!skuAttrs.isNullOrBlank()) "规格：$skuAttrs" else "规格：默认"

                // 设置商品单价
                val priceValue = unitPrice.toDoubleOrNull() ?: 0.0
                priceTv.text = "¥${String.format("%.2f", priceValue)}"

                // 设置商品数量（确保至少为1）
                val displayQuantity = if (quantity <= 0) 1 else quantity
                quantityTv.text = "×$displayQuantity"

                // 加载商品图片
                if (!productImage.isNullOrBlank()) {
                    ImageLoader.loadImage(itemView.context, productImage, imageView)
                } else {
                    imageView.setImageResource(R.drawable.bg_image_placeholder)
                }

                // 设置退款次数
                refundCountText.text = "退款$refundCount 次"

                // 计算总退款金额 = 单价 × 数量
                val totalAmount = priceValue * displayQuantity
                totalRefundAmountText.text = "退款总额：¥${String.format("%.2f", totalAmount)}"

                // 设置状态标签和颜色，并计算退款金额
                val refundedAmount = priceValue * displayQuantity
                val (statusText, statusColor, bgColor) = when (latestStatus.uppercase()) {
                    "REFUNDED", "REFUND_COMPLETED" -> {
                        // 已退款状态：显示退款金额
                        refundAmountText.text = "已退款：¥${String.format("%.2f", refundedAmount)}"
                        refundAmountText.visibility = View.VISIBLE
                        Triple("已退款", "#4CAF50", "#4CAF50")
                    }
                    "APPROVED" -> {
                        // 已批准状态：显示批准金额
                        refundAmountText.text = "已批准：¥${String.format("%.2f", refundedAmount)}"
                        refundAmountText.visibility = View.VISIBLE
                        Triple("已批准", "#2196F3", "#2196F3")
                    }
                    "REJECTED" -> {
                        refundAmountText.visibility = View.GONE
                        Triple("已拒绝", "#F44336", "#F44336")
                    }
                    "PENDING" -> {
                        refundAmountText.visibility = View.GONE
                        Triple(if (hasActiveRefund) "退款中" else "待处理", "#FFA500", "#FFA500")
                    }
                    else -> {
                        refundAmountText.visibility = View.GONE
                        Triple("待处理", "#FFA500", "#FFA500")
                    }
                }

                statusTv.text = statusText
                try {
                    statusTv.background.setTint(android.graphics.Color.parseColor(bgColor))
                } catch (_: Exception) {}

                // 点击事件
                container.setOnClickListener {
                    onItemClick(itemId, items)
                }
            }
        }
    }

    // ==================== 退款历史记录适配器 ====================

    inner class RefundHistoryAdapter(
        private val dataList: MutableList<Map<String, Any>>
    ) : RecyclerView.Adapter<RefundHistoryAdapter.ViewHolder>() {

        fun clearData() {
            dataList.clear()
            notifyDataSetChanged()
        }

        fun addData(newData: List<Map<String, Any>>) {
            val startPosition = dataList.size
            dataList.addAll(newData)
            notifyItemRangeInserted(startPosition, newData.size)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_refund_history_new, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(dataList[position], position == dataList.lastIndex)
        }

        override fun getItemCount(): Int = dataList.size

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val refundIdText: TextView = view.findViewById(R.id.refundIdText)
            private val refundStatusTag: TextView = view.findViewById(R.id.refundStatusTag)
            private val refundAmountText: TextView = view.findViewById(R.id.refundAmountText)
            private val refundTimeText: TextView = view.findViewById(R.id.refundTimeText)
            private val refundReasonText: TextView = view.findViewById(R.id.refundReasonText)
            private val rejectReasonText: TextView = view.findViewById(R.id.rejectReasonText)
            private val divider: View = view.findViewById(R.id.divider)

            fun bind(item: Map<String, Any>, isLast: Boolean) {
                val refundId = (item["refundId"] as? Number)?.toLong() ?: 0L
                val refundStatus = item["refundStatus"] as? String ?: "PENDING"
                val refundStatusDisplay = item["refundStatusDisplay"] as? String ?: "待处理"
                val amount = item["amount"] as? String ?: "0.00"
                val reason = item["reason"] as? String
                val rejectReason = item["rejectReason"] as? String
                val createdAt = item["createdAt"] as? String

                // 退款单号
                refundIdText.text = "退款单号：#${refundId}"

                // 状态标签
                refundStatusTag.text = refundStatusDisplay
                val (statusColor, bgColor) = when (refundStatus.uppercase()) {
                    "REFUNDED" -> "#FFFFFF" to "#4CAF50"
                    "APPROVED" -> "#FFFFFF" to "#2196F3"
                    "REJECTED" -> "#FFFFFF" to "#F44336"
                    else -> "#FFFFFF" to "#FFA500"
                }
                try {
                    refundStatusTag.setTextColor(android.graphics.Color.parseColor(statusColor))
                    refundStatusTag.background.setTint(android.graphics.Color.parseColor(bgColor))
                } catch (_: Exception) {}

                // 退款金额
                try {
                    val amountValue = amount.toDoubleOrNull() ?: 0.0
                    refundAmountText.text = "退款金额：¥${String.format("%.2f", amountValue)}"
                } catch (_: Exception) {
                    refundAmountText.text = "退款金额：¥$amount"
                }

                // 申请时间
                if (!createdAt.isNullOrBlank()) {
                    refundTimeText.text = formatDateTime(createdAt)
                } else {
                    refundTimeText.text = "--"
                }

                // 退款原因
                if (!reason.isNullOrBlank()) {
                    refundReasonText.visibility = View.VISIBLE
                    refundReasonText.text = "退款原因：$reason"
                } else {
                    refundReasonText.visibility = View.GONE
                }

                // 拒绝原因
                if (!rejectReason.isNullOrBlank() && refundStatus.uppercase() == "REJECTED") {
                    rejectReasonText.visibility = View.VISIBLE
                    rejectReasonText.text = "拒绝原因：$rejectReason"
                } else {
                    rejectReasonText.visibility = View.GONE
                }

                // 最后一个item隐藏分割线
                divider.visibility = if (isLast) View.GONE else View.VISIBLE
            }
        }
    }

    /**
     * 格式化日期时间
     */
    private fun formatDateTime(dateTimeStr: String): String {
        return try {
            if (dateTimeStr.length >= 19) {
                val inputFormat = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss")
                inputFormat.timeZone = java.util.TimeZone.getTimeZone("UTC")
                val date = inputFormat.parse(dateTimeStr.substring(0, 19))

                val outputFormat = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
                outputFormat.timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
                date?.let { outputFormat.format(it) } ?: dateTimeStr
            } else {
                dateTimeStr
            }
        } catch (_: Exception) {
            dateTimeStr
        }
    }
}
