package com.tiktok.android_app

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tiktok.android_app.model.OrderItem
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.ApplyRefundRequest
import com.tiktok.android_app.network.RefundItemRequest
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.ImageLoader
import retrofit2.Call
import retrofit2.Response

/**
 * 退款申请页面（支持按商品退款）
 */
class RefundApplyActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ORDER_ID = "extra_order_id"
        const val EXTRA_ORDER_NO = "extra_order_no"
        const val EXTRA_ORDER_AMOUNT = "extra_order_amount"
        const val EXTRA_ORDER_ITEMS = "extra_order_items"  // 订单商品列表
    }

    private lateinit var backBtn: View
    private lateinit var titleTv: TextView
    private lateinit var orderNoTv: TextView
    private lateinit var orderAmountTv: TextView
    private lateinit var refundAmountHintTv: TextView
    private lateinit var refundAmountEt: TextView
    private lateinit var reasonLayout: LinearLayout  // 退款原因按钮
    private lateinit var reasonContentLayout: LinearLayout  // 退款原因内容显示区域
    private lateinit var reasonContent: TextView           // 退款原因内容文本
    private var refundReason: String = ""            // 存储退款原因
    private lateinit var submitBtn: View
    private lateinit var loadingView: View
    // 新增：按商品退款相关
    private lateinit var refundTypeGroup: RadioGroup
    private lateinit var refundTypeAll: RadioButton
    private lateinit var refundTypeItem: RadioButton
    private lateinit var refundTypeItemHint: TextView
    private lateinit var selectProductLayout: LinearLayout
    private lateinit var selectProductCard: LinearLayout
    private lateinit var selectedProductCountTv: TextView
    private var orderItems: List<OrderItem> = emptyList()
    private var selectedOrderItem: OrderItem? = null
    private val selectedOrderItems = mutableListOf<OrderItem>() // 多选列表

    private val api by lazy { ApiClient.createService(MallApi::class.java) }
    private var orderId: Long = 0L
    private var orderNo: String = ""
    private var orderAmount: String = ""
    private var maxRefundAmount: Double = 0.0
    private var originalMaxRefundAmount: Double = 0.0  // 保存原始可退款金额
    private var isUpdatingRefundType = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_refund_apply)

        // 设置状态栏图标为深色
        try {
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        orderId = intent.getLongExtra(EXTRA_ORDER_ID, 0L)
        orderNo = intent.getStringExtra(EXTRA_ORDER_NO) ?: ""
        orderAmount = intent.getStringExtra(EXTRA_ORDER_AMOUNT) ?: "0.00"

        if (orderId <= 0L) {
            UnifiedToast.showErrorCenter(this, "订单信息无效", ColorTheme.DARK_TRANSPARENT)
            finish()
            return
        }

        initViews()
        setupClickListeners()
        displayOrderInfo()
    }

    private fun initViews() {
        backBtn = findViewById(R.id.refundApplyBackBtn)
        titleTv = findViewById(R.id.refundApplyTitle)
        orderNoTv = findViewById(R.id.refundOrderNo)
        orderAmountTv = findViewById(R.id.refundOrderAmount)
        refundAmountHintTv = findViewById(R.id.refundAmountHint)
        refundAmountEt = findViewById(R.id.refundAmountEt)
        reasonLayout = findViewById(R.id.reasonLayout)
        reasonContentLayout = findViewById(R.id.refundReasonContentLayout)
        reasonContent = findViewById(R.id.refundReasonContent)
        submitBtn = findViewById(R.id.refundSubmitBtn)
        loadingView = findViewById(R.id.refundApplyLoading)

        // 按商品退款相关视图
        refundTypeGroup = findViewById(R.id.refundTypeGroup)
        refundTypeAll = findViewById(R.id.refundTypeAll)
        refundTypeItem = findViewById(R.id.refundTypeItem)
        refundTypeItemHint = findViewById(R.id.refundTypeItemHint)
        selectProductLayout = findViewById(R.id.selectProductLayout)
        selectProductCard = findViewById(R.id.selectProductCard)
        selectedProductCountTv = findViewById(R.id.selectedProductCountTv)

        // 设置退款类型选择监听
        refundTypeGroup.setOnCheckedChangeListener { _, checkedId ->
            if (isUpdatingRefundType) return@setOnCheckedChangeListener

            when (checkedId) {
                R.id.refundTypeAll -> {
                    selectProductLayout.visibility = View.GONE
                    selectedOrderItem = null
                    selectedOrderItems.clear()
                    updateSelectedProductDisplay()
                    // 使用原始可退款商品总金额，而不是当前已被重置的maxRefundAmount
                    updateMaxRefundAmount(originalMaxRefundAmount)
                    refundAmountEt.setText(String.format("%.2f", originalMaxRefundAmount))
                }
                R.id.refundTypeItem -> {
                    val availableItems = orderItems.filter { it.refundStatus == "NONE" }
                    selectProductLayout.visibility = View.VISIBLE
                    // 清空之前的选中状态
                    selectedOrderItem = null
                    selectedOrderItems.clear()
                    updateSelectedProductDisplay()
                    // 先将退款金额设为0，等用户选择商品后再更新
                    updateMaxRefundAmount(0.0)
                    refundAmountEt.setText("0.00")
                    if (availableItems.isEmpty()) {
                        // 没有可退款的商品
                        UnifiedToast.showCenter(this, "暂无可退款的商品", ColorTheme.DARK_TRANSPARENT)
                        updateMaxRefundAmount(0.0)
                    } else {
                        // 有可退款的商品
                        showProductSelectionDialog()
                    }
                }
            }
        }

        // 设置选择商品按钮点击事件
        selectProductCard.setOnClickListener {
            showProductSelectionDialog()
        }

        // 设置退款原因区域的点击事件 - 弹出对话框输入
        reasonLayout.setOnClickListener {
            showReasonDialog()
        }

        // 初始化退款原因显示
        updateReasonDisplay("")
    }

    /**
     * 更新退款原因的显示
     */
    private fun updateReasonDisplay(reason: String) {
        refundReason = reason
        if (reason.isEmpty()) {
            reasonContentLayout.visibility = View.GONE
        } else {
            reasonContent.text = reason
            reasonContentLayout.visibility = View.VISIBLE
        }
    }

    /**
     * 显示退款原因输入对话框（底部弹出）
     */
    private fun showReasonDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_refund_reason, null)
        val reasonInput = dialogView.findViewById<EditText>(R.id.reasonInput)
        val reasonCount = dialogView.findViewById<TextView>(R.id.reasonCount)
        val btnCancel = dialogView.findViewById<TextView>(R.id.btnCancel)
        val btnConfirm = dialogView.findViewById<TextView>(R.id.btnConfirm)

        // 设置初始内容
        reasonInput.setText(refundReason)
        reasonInput.setSelection(refundReason.length)
        updateDialogReasonCount(reasonInput.text.length, reasonCount)

        // 输入监听
        reasonInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateDialogReasonCount(s?.length ?: 0, reasonCount)
            }
        })

        // 使用 BottomSheetDialog
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(dialogView)

        // 设置键盘弹出模式
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        // 展开到最大高度
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                val behavior = BottomSheetBehavior.from(it)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
            }
            // 延迟弹出键盘
            reasonInput.postDelayed({
                reasonInput.requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(reasonInput, InputMethodManager.SHOW_IMPLICIT)
            }, 200)
        }

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnConfirm.setOnClickListener {
            val reason = reasonInput.text.toString().trim()
            // 如果没有输入，清空退款原因
            if (reason.isEmpty()) {
                refundReason = ""
                updateReasonDisplay("")
            } else {
                updateReasonDisplay(reason)
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * 更新对话框中的字数统计
     */
    private fun updateDialogReasonCount(length: Int, countTv: TextView) {
        countTv.text = "$length/100"
    }

    /**
     * 更新选择商品后的显示
     */
    private fun updateSelectedProductDisplay() {
        if (selectedOrderItems.isNotEmpty()) {
            selectedProductCountTv.visibility = View.VISIBLE
            selectedProductCountTv.text = "已选择 ${selectedOrderItems.size} 件商品"
        } else {
            selectedProductCountTv.visibility = View.GONE
        }
    }

    /**
     * 处理退款类型选择
     */
    private fun onRefundTypeSelected(radioButton: RadioButton) {
        isUpdatingRefundType = true
        when (radioButton.id) {
            R.id.refundTypeAll -> {
                selectProductLayout.visibility = View.GONE
                selectedOrderItem = null
                selectedOrderItems.clear()
                updateSelectedProductDisplay()
                // 使用原始可退款商品总金额，而不是当前已被重置的maxRefundAmount
                updateMaxRefundAmount(originalMaxRefundAmount)
                refundAmountEt.setText(String.format("%.2f", originalMaxRefundAmount))
            }
            R.id.refundTypeItem -> {
                val availableItems = orderItems.filter { it.refundStatus == "NONE" }
                selectProductLayout.visibility = View.VISIBLE
                // 清空之前的选中状态
                selectedOrderItem = null
                selectedOrderItems.clear()
                updateSelectedProductDisplay()
                // 先将退款金额设为0，等用户选择商品后再更新
                updateMaxRefundAmount(0.0)
                refundAmountEt.setText("0.00")
                if (availableItems.isEmpty()) {
                    UnifiedToast.showCenter(this, "暂无可退款的商品", ColorTheme.DARK_TRANSPARENT)
                    updateMaxRefundAmount(0.0)
                } else {
                    showProductSelectionDialog()
                }
            }
        }
        isUpdatingRefundType = false
    }

    /**
     * 显示商品选择弹窗
     */
    private fun showProductSelectionDialog() {
        // 获取可退款商品（排除已退款和退款中的）
        val availableItems = orderItems.filter { it.refundStatus == "NONE" }

        if (availableItems.isEmpty()) {
            // 检查是否有商品信息
            if (orderItems.isEmpty()) {
                UnifiedToast.showCenter(this, "该订单暂无商品信息", ColorTheme.DARK_TRANSPARENT)
            } else {
                // 统计退款状态
                val refundingCount = orderItems.count { it.refundStatus == "REQUESTED" || it.refundStatus == "APPROVED" }
                val refundedCount = orderItems.count { it.refundStatus == "REFUNDED" }
                val rejectedCount = orderItems.count { it.refundStatus == "REJECTED" }
                val message = buildString {
                    if (refundingCount > 0) {
                        append("• $refundingCount 个商品正在退款中\n")
                    }
                    if (refundedCount > 0) {
                        append("• $refundedCount 个商品已退款\n")
                    }
                    if (rejectedCount > 0) {
                        append("• $rejectedCount 个商品退款申请已被拒绝，无法再次申请\n")
                    }
                    if (isEmpty()) {
                        append("暂无可退款的商品")
                    } else {
                        append("\n如需帮助，请联系客服")
                    }
                }
                AlertDialog.Builder(this)
                    .setTitle("提示")
                    .setMessage(message)
                    .setPositiveButton("我知道了", null)
                    .show()
            }
            return
        }

        // 创建自定义对话框
        val dialogView = layoutInflater.inflate(R.layout.dialog_select_product, null)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        // 设置对话框圆角背景
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        try {
            val widthPx = (resources.displayMetrics.density * 320).toInt()
            dialog.window?.setLayout(widthPx, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        } catch (_: Exception) {}

        // 初始化视图
        val btnClose = dialogView.findViewById<View>(R.id.btnClose)
        val recyclerView = dialogView.findViewById<RecyclerView>(R.id.recyclerView)
        val btnSelectAll = dialogView.findViewById<TextView>(R.id.btnSelectAll)
        val tvSelectedCount = dialogView.findViewById<TextView>(R.id.tvSelectedCount)
        val tvSelectedAmount = dialogView.findViewById<TextView>(R.id.tvSelectedAmount)
        val btnConfirm = dialogView.findViewById<TextView>(R.id.btnConfirm)

        // 不清空选择状态，保持之前的选择记录

        // 更新选中数量的函数
        fun updateDialogSelectedCount(tvCount: TextView, tvAmount: TextView, btnAll: TextView, total: Int) {
            val count = selectedOrderItems.size
            tvCount.text = "已选择 $count 件"
            // 计算选中商品的总价
            val selectedTotal = selectedOrderItems.sumOf { it.totalPrice.toDoubleOrNull() ?: 0.0 }
            tvAmount.text = "退款金额：¥${String.format("%.2f", selectedTotal)}"
            btnAll.text = if (count == total) "取消全选" else "全选"
        }

        /**
         * 计算并返回选中商品的总价
         */
        fun getSelectedTotalAmount(): Double {
            return selectedOrderItems.sumOf { it.totalPrice.toDoubleOrNull() ?: 0.0 }
        }

        // 设置商品列表（支持多选）
        recyclerView.layoutManager = LinearLayoutManager(this)
        // 先声明变量
        var productAdapter: SelectProductAdapter? = null
        productAdapter = SelectProductAdapter(availableItems, selectedOrderItems) { item ->
            // 切换选中状态
            val index = selectedOrderItems.indexOfFirst { it.id == item.id }
            if (index >= 0) {
                selectedOrderItems.removeAt(index)
            } else {
                selectedOrderItems.add(item)
            }
            productAdapter?.notifyDataSetChanged()
            // 实时更新选中数量和金额
            updateDialogSelectedCount(tvSelectedCount, tvSelectedAmount, btnSelectAll, availableItems.size)
        }
        recyclerView.adapter = productAdapter

        // 全选/取消全选
        btnSelectAll.setOnClickListener {
            if (selectedOrderItems.size == availableItems.size) {
                selectedOrderItems.clear()
            } else {
                selectedOrderItems.clear()
                selectedOrderItems.addAll(availableItems)
            }
            productAdapter.notifyDataSetChanged()
            // 更新选中数量和金额
            updateDialogSelectedCount(tvSelectedCount, tvSelectedAmount, btnSelectAll, availableItems.size)
        }

        // 初始化显示
        updateDialogSelectedCount(tvSelectedCount, tvSelectedAmount, btnSelectAll, availableItems.size)

        // 确定按钮
        btnConfirm.setOnClickListener {
            if (selectedOrderItems.isEmpty()) {
                UnifiedToast.showCenter(this, "请选择要退款的商品", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 检查是否全选
            if (selectedOrderItems.size == availableItems.size) {
                // 显示深色半透明提示
                UnifiedToast.showCenter(this, "已自动切换为整单退款", ColorTheme.DARK_TRANSPARENT)

                // 自动切换为整单退款
                isUpdatingRefundType = true
                refundTypeAll.isChecked = true
                isUpdatingRefundType = false
                onRefundTypeSelected(refundTypeAll)
                selectedOrderItems.clear()

                // 延迟关闭对话框，确保 Toast 有时间显示
                Handler(Looper.getMainLooper()).postDelayed({
                    dialog.dismiss()
                }, 500)
            } else {
                // 部分退款：显示选中数量并更新退款金额
                isUpdatingRefundType = true
                refundTypeItem.isChecked = true
                isUpdatingRefundType = false
                // 计算选中商品的总价并更新主页面
                val selectedTotal = selectedOrderItems.sumOf { it.totalPrice.toDoubleOrNull() ?: 0.0 }
                updateMaxRefundAmount(selectedTotal)
                // 设置退款金额输入框的值为选中商品的总价
                refundAmountEt.setText(String.format("%.2f", selectedTotal))
                updateSelectedProductDisplay()
                dialog.dismiss()
            }
        }

        // 关闭按钮
        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    /**
     * 选择商品适配器
     */
    private class SelectProductAdapter(
        private val items: List<OrderItem>,
        private val selectedItems: List<OrderItem>,
        private val onItemClick: (OrderItem) -> Unit
    ) : RecyclerView.Adapter<SelectProductAdapter.ViewHolder>() {

        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val productItemLayout: LinearLayout = view.findViewById(R.id.productItemLayout)
            val imageView: android.widget.ImageView = view.findViewById(R.id.productImage)
            val nameView: TextView = view.findViewById(R.id.productName)
            val specView: TextView = view.findViewById(R.id.productSpec)
            val qtyView: TextView = view.findViewById(R.id.productQty)
            val priceView: TextView = view.findViewById(R.id.productPrice)
            val checkBackground: View = view.findViewById(R.id.checkBackground)
            val checkIcon: ImageView = view.findViewById(R.id.checkIcon)
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_select_product, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val isSelected = selectedItems.any { it.id == item.id }

            holder.nameView.text = item.productTitle ?: item.productName ?: "商品"
            holder.specView.text = "规格：${item.skuAttrs ?: "默认"}"
            holder.qtyView.text = "×${item.quantity}"
            holder.priceView.text = "¥${item.totalPrice}"

            // 加载图片
            if (!item.productImage.isNullOrEmpty()) {
                ImageLoader.loadImage(holder.itemView.context, item.productImage!!, holder.imageView)
            } else if (!item.productImageUrl.isNullOrEmpty()) {
                ImageLoader.loadImage(holder.itemView.context, item.productImageUrl!!, holder.imageView)
            } else {
                holder.imageView.setImageResource(R.drawable.bg_image_placeholder)
            }

            // 更新选中状态
            holder.productItemLayout.isSelected = isSelected
            holder.checkIcon.visibility = if (isSelected) View.VISIBLE else View.GONE

            holder.itemView.setOnClickListener {
                onItemClick(item)
            }
        }

        override fun getItemCount() = items.size
    }

    /**
     * 更新最大可退款金额
     */
    private fun updateMaxRefundAmount(amount: Double) {
        maxRefundAmount = amount
        refundAmountHintTv.text = "可退款金额：¥${String.format("%.2f", amount)}"

        // 验证当前输入金额
        val currentAmount = refundAmountEt.text.toString().toDoubleOrNull() ?: 0.0
        if (currentAmount > amount) {
            refundAmountEt.setText(String.format("%.2f", amount))
        }
    }

    /**
     * 更新退款原因字数统计
     */
    private fun setupClickListeners() {
        backBtn.setOnClickListener {
            finish()
        }

        submitBtn.setOnClickListener {
            submitRefund()
        }
    }

    private fun Int.dpToPx(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }

    private fun displayOrderInfo() {
        titleTv.text = "申请退款"
        orderNoTv.text = orderNo

        // 解析订单商品列表
        try {
            val itemsJson = intent.getStringExtra(EXTRA_ORDER_ITEMS)
            if (!itemsJson.isNullOrEmpty()) {
                // 使用简单的解析方式（实际项目中建议使用 Gson 等库）
                orderItems = parseOrderItems(itemsJson)
            }
        } catch (e: Exception) {
            Log.e("RefundApplyActivity", "解析商品列表失败", e)
            orderItems = emptyList()
        }

        // 显示订单金额
        // 计算可退款商品的总金额（只计算 refundStatus == "NONE" 的商品）
        val availableItems = orderItems.filter { it.refundStatus == "NONE" }
        val availableRefundAmount = availableItems.sumOf { item ->
            item.totalPrice?.toDoubleOrNull() ?: 0.0
        }

        try {
            orderAmountTv.text = "¥${String.format("%.2f", availableRefundAmount)}"
            maxRefundAmount = availableRefundAmount
            originalMaxRefundAmount = availableRefundAmount  // 保存原始可退款金额
            // 默认填充可退款金额
            refundAmountEt.setText(String.format("%.2f", availableRefundAmount))
        } catch (_: Exception) {
            orderAmountTv.text = "¥$availableRefundAmount"
            refundAmountEt.setText(availableRefundAmount.toString())
            originalMaxRefundAmount = availableRefundAmount
        }

        // 根据可退款商品数量设置默认选项
        if (availableItems.size == 1) {
            // 只剩一件可退款商品，隐藏部分退款选项，默认使用整单退款
            refundTypeItem.visibility = View.GONE
            refundTypeItemHint.visibility = View.GONE
            refundTypeAll.isChecked = true
            selectProductLayout.visibility = View.GONE
            refundAmountEt.setText(String.format("%.2f", availableRefundAmount))
        } else if (availableItems.isNotEmpty()) {
            // 多件可退款商品，显示所有选项，默认选择整单退款
            refundTypeItem.visibility = View.VISIBLE
            refundTypeItemHint.visibility = View.VISIBLE
            refundTypeAll.isChecked = true
            selectProductLayout.visibility = View.GONE
            // 整单退款时设置退款金额为可退款商品总金额
            refundAmountEt.setText(String.format("%.2f", availableRefundAmount))
        } else {
            // 没有可退款的商品
            refundTypeItem.visibility = View.GONE
            refundTypeItemHint.visibility = View.GONE
            refundTypeAll.isChecked = true
            selectProductLayout.visibility = View.GONE
            UnifiedToast.showCenter(this, "暂无可退款的商品", ColorTheme.DARK_TRANSPARENT)
        }

        refundAmountHintTv.text = "可退款金额：¥${String.format("%.2f", maxRefundAmount)}"
    }

    /**
     * 解析订单商品列表
     */
    private fun parseOrderItems(json: String): List<OrderItem> {
        return try {
            val gson = Gson()
            val type = object : TypeToken<List<OrderItem>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            Log.e("RefundApplyActivity", "解析商品列表失败", e)
            emptyList()
        }
    }

    private fun submitRefund() {
        val reason = refundReason
        val amountStr = refundAmountEt.text.toString().trim()

        // 验证金额
        if (amountStr.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请输入退款金额", ColorTheme.DARK_TRANSPARENT)
            return
        }

        val amount = try {
            amountStr.toDoubleOrNull()
        } catch (_: Exception) {
            null
        }

        if (amount == null || amount <= 0) {
            UnifiedToast.showErrorCenter(this, "请输入有效的退款金额", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 验证最大退款金额
        if (amount > maxRefundAmount) {
            UnifiedToast.showErrorCenter(this, "退款金额不能超过可退款金额", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 验证原因（可选）
        if (reason.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "请填写退款原因", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 验证是否选择了商品（按商品退款时）
        if (refundTypeItem.isChecked && selectedOrderItems.isEmpty()) {
            UnifiedToast.showErrorCenter(this, "当前还未选择退款商品", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 获取用户ID
        val userId = getCurrentUserId()
        if (userId <= 0L) {
            UnifiedToast.showErrorCenter(this, "无法获取用户信息，请重新登录", ColorTheme.DARK_TRANSPARENT)
            return
        }

        showLoading(true)

        // 直接提交退款申请
        actuallySubmitRefund(userId, amountStr, reason)
    }

    /**
     * 实际提交退款申请
     */
    private fun actuallySubmitRefund(userId: Long, amountStr: String, reason: String) {
        // 构建商品列表
        val items = if (refundTypeItem.isChecked && selectedOrderItems.isNotEmpty()) {
            // 部分退款：选择的多商品
            selectedOrderItems.map { item ->
                RefundItemRequest(
                    orderItemId = item.id,
                    quantity = item.quantity
                )
            }
        } else {
            // 整单退款：只获取未退款商品（refundStatus == "NONE"）
            val availableItems = orderItems.filter { it.refundStatus == "NONE" }
            if (availableItems.isEmpty()) {
                UnifiedToast.showErrorCenter(this, "暂无可退款的商品", ColorTheme.DARK_TRANSPARENT)
                return
            }
            availableItems.map { item ->
                RefundItemRequest(
                    orderItemId = item.id,
                    quantity = item.quantity
                )
            }
        }

        val refundScope = if (refundTypeItem.isChecked && selectedOrderItems.isNotEmpty()) {
            "PARTIAL"
        } else {
            "FULL"
        }

        val request = ApplyRefundRequest(
            userId = userId,
            orderId = orderId,
            items = items,
            reason = reason,
            refundScope = refundScope
        )

        api.applyRefund(orderId, request).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                showLoading(false)

                if (response.isSuccessful) {
                    try {
                        val body = response.body()
                        if (body != null) {
                            val success = body["success"] as? Boolean ?: false
                            if (success) {
                                val refundTypeText = if (refundScope == "FULL") "订单" else "${selectedOrderItems.size}件商品"
                                UnifiedToast.showSuccessCenter(
                                    this@RefundApplyActivity,
                                    "退款申请已提交，等待商家审批（7天内未处理将自动同意）",
                                    ColorTheme.DARK_TRANSPARENT
                                )
                                // 发送广播刷新订单列表
                                sendOrderRefreshBroadcast()
                                finish()
                            } else {
                                val message = body["message"] as? String ?: "提交失败"
                                UnifiedToast.showErrorCenter(this@RefundApplyActivity, message, ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        UnifiedToast.showErrorCenter(this@RefundApplyActivity, "处理响应失败", ColorTheme.DARK_TRANSPARENT)
                    }
                } else {
                    UnifiedToast.showErrorCenter(this@RefundApplyActivity, "提交失败：${response.code()}", ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                showLoading(false)
                UnifiedToast.showErrorCenter(this@RefundApplyActivity, "网络请求失败：${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    private fun getCurrentUserId(): Long {
        // 从 app_prefs 获取用户ID（与 OrderListActivity 一致）
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val userIdStr = prefs.getString("user_id", "") ?: ""
        return userIdStr.toLongOrNull() ?: 0L
    }

    private fun showLoading(show: Boolean) {
        loadingView.visibility = if (show) View.VISIBLE else View.GONE
        submitBtn.isEnabled = !show
    }

    private fun sendOrderRefreshBroadcast() {
        try {
            val intent = Intent(OrderDetailActivity.ACTION_ORDER_REFRESH)
            LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
            Log.d("RefundApplyActivity", "已发送订单列表刷新广播")
        } catch (e: Exception) {
            Log.e("RefundApplyActivity", "发送订单列表刷新广播失败", e)
        }
    }
}
