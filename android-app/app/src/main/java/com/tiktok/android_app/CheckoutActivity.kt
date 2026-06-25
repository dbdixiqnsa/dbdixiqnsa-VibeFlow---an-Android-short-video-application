package com.tiktok.android_app

import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.tiktok.android_app.network.CreateOrderItem
import com.tiktok.android_app.network.CreateOrderRequest
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.AddressResponse
import com.tiktok.android_app.network.AddressRequest
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.AddAddressActivity
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.widget.EditText
import android.view.inputmethod.EditorInfo
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.Editable
import android.text.TextWatcher
import android.widget.LinearLayout
import android.view.Gravity
import android.util.TypedValue
import android.widget.TextView
import android.util.Log
import android.content.Intent
import android.app.Activity
import android.app.Dialog
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.network.ItemType

import kotlinx.coroutines.*

class CheckoutActivity : AppCompatActivity() {

    private lateinit var productContainer: LinearLayout
    private lateinit var payBtnLabel: TextView
    private lateinit var payBtnAmount: TextView
    private lateinit var paymentRowAlipay: View
    private lateinit var paymentRowWeChat: View
    private lateinit var paymentCheckboxAlipay: ImageView
    private lateinit var paymentCheckboxWeChat: ImageView
    private var selectedPayment: String = "ALIPAY"
    private lateinit var productTotalLabel: TextView
    private lateinit var productTotalCount: TextView
    private val api by lazy { com.tiktok.android_app.network.ApiClient.createService(MallApi::class.java) }
    private val REQUEST_ADDRESS_PICKER = 3001
    private val checkoutItems = mutableListOf<com.tiktok.android_app.CartItem>()
    private lateinit var remarkRow: View
    private lateinit var valueRemark: TextView
    private var remarkText: String = ""
    private lateinit var paymentStatusView: TextView
    private var isPaymentPanelExpanded: Boolean = false

    // 地址列表相关
    private var addressDialog: com.google.android.material.bottomsheet.BottomSheetDialog? = null
    private var addressRecyclerView: RecyclerView? = null
    private lateinit var addressBodyView: TextView

    // 优惠券相关
    private val REQUEST_COUPON_SELECT = 3002
    private var selectedCouponId: Long? = null
    private var selectedCouponDiscount: Double = 0.0
    private lateinit var valueCoupon: TextView
    private lateinit var couponDiscountRow: View
    private lateinit var dividerLine: View
    private lateinit var couponDiscountAmount: TextView
    private lateinit var productFinalPrice: TextView
    private var orderTotalAmount: Double = 0.0

    // 记录当前选中的地址信息，用于验证地址是否有效
    private var currentSelectedAddress: AddressResponse? = null
    // 记录是否有有效的收货地址
    private var hasValidAddress: Boolean = false

    /**
     * 从服务器API获取地址列表（异步挂起函数）
     */
    private suspend fun loadAddressesFromApi(): List<AddressResponse> {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val token = prefs.getString("user_token", "") ?: ""
        if (token.isEmpty()) {
            Log.w("CheckoutActivity", "loadAddressesFromApi: 用户未登录")
            return emptyList()
        }

        val api = com.tiktok.android_app.network.ApiClient.createService(UserApiService::class.java)
        Log.d("CheckoutActivity", "loadAddressesFromApi: 开始调用 API")

        val response = api.getAddresses()
        Log.d("CheckoutActivity", "loadAddressesFromApi: API响应 code=${response.code()}, isSuccessful=${response.isSuccessful}")

        if (response.isSuccessful && response.body()?.code == 200) {
            val data = response.body()?.data
            Log.d("CheckoutActivity", "loadAddressesFromApi: 获取到 ${data?.size ?: 0} 条地址")
            return data ?: emptyList()
        } else {
            Log.e("CheckoutActivity", "loadAddressesFromApi: API调用失败, code=${response.code()}")
            return emptyList()
        }
    }

    /**
     * 从服务器删除地址（异步挂起函数）
     */
    private suspend fun deleteAddressFromServer(addressId: Long): Boolean {
        try {
            val api = com.tiktok.android_app.network.ApiClient.createService(UserApiService::class.java)
            val response = api.deleteAddress(addressId)
            return response.isSuccessful && response.body()?.code == 200
        } catch (e: Exception) {
            Log.e("CheckoutActivity", "deleteAddressFromServer failed", e)
            return false
        }
    }

    /**
     * 设置默认地址（异步挂起函数）
     */
    private suspend fun setDefaultAddressOnServer(addressId: Long): Boolean {
        try {
            val api = com.tiktok.android_app.network.ApiClient.createService(UserApiService::class.java)
            val response = api.setDefaultAddress(addressId)
            return response.isSuccessful && response.body()?.code == 200
        } catch (e: Exception) {
            Log.e("CheckoutActivity", "setDefaultAddressOnServer failed", e)
            return false
        }
    }

    /**
     * 地址列表 RecyclerView Adapter
     */
    inner class AddressAdapter(
        private var addresses: List<AddressResponse>,
        private val selectedAddressId: Long
    ) : RecyclerView.Adapter<AddressAdapter.ViewHolder>() {

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val region: TextView = itemView.findViewById(R.id.addressRegion)
            val detail: TextView = itemView.findViewById(R.id.addressDetail)
            val namePhone: TextView = itemView.findViewById(R.id.addressNamePhone)
            val actionSetDefaultText: TextView = itemView.findViewById(R.id.actionSetDefaultText)
            val actionCurrentTag: TextView = itemView.findViewById(R.id.actionCurrentTag)
            val actionDelete: TextView = itemView.findViewById(R.id.actionDelete)
            val actionCopy: TextView = itemView.findViewById(R.id.actionCopy)
            val actionEdit: TextView = itemView.findViewById(R.id.actionEdit)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_address, parent, false)
            return ViewHolder(v)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val addr = addresses[position]
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)

            // 构建地区显示文本
            val regionText = buildString {
                addr.province?.takeIf { it.isNotEmpty() }?.let { append(it) }
                addr.city?.takeIf { it.isNotEmpty() }?.let {
                    if (isNotEmpty()) append(" ")
                    append(it)
                }
                addr.district?.takeIf { it.isNotEmpty() }?.let {
                    if (isNotEmpty()) append(" ")
                    append(it)
                }
            }
            holder.region.text = regionText.ifEmpty { "未设置地区" }
            // 使用单独的详细地址字段，避免与省市区重复
            holder.detail.text = addr.address ?: addr.fullAddress
            holder.namePhone.text = "${addr.recipient} ${addr.phone}"

            // 判断是否是默认地址和当前使用地址
            val isDefault = addr.isDefault
            val isCurrentUsing = addr.id == selectedAddressId

            // 设置状态样式
            // 优先级：当前使用 > 默认地址 > 普通地址
            when {
                isCurrentUsing && isDefault -> {
                    // 当前使用且是默认地址
                    holder.itemView.setBackgroundResource(R.drawable.bg_address_item_current)
                    holder.actionSetDefaultText.text = "默认地址"
                    holder.actionSetDefaultText.setTextColor(android.graphics.Color.parseColor("#999999"))
                    holder.actionSetDefaultText.isClickable = false
                    holder.actionCurrentTag.visibility = android.view.View.VISIBLE
                    holder.actionCurrentTag.text = "当前使用"
                    holder.actionCurrentTag.setTextColor(android.graphics.Color.parseColor("#FF9500"))
                }
                isCurrentUsing -> {
                    // 当前使用但不是默认地址
                    holder.itemView.setBackgroundResource(R.drawable.bg_address_item_current)
                    holder.actionSetDefaultText.text = "设为默认"
                    holder.actionSetDefaultText.setTextColor(android.graphics.Color.parseColor("#FF4C6B"))
                    holder.actionSetDefaultText.isClickable = true
                    holder.actionCurrentTag.visibility = android.view.View.VISIBLE
                    holder.actionCurrentTag.text = "当前使用"
                    holder.actionCurrentTag.setTextColor(android.graphics.Color.parseColor("#FF9500"))
                }
                isDefault -> {
                    // 默认地址（不是当前使用）
                    holder.itemView.setBackgroundResource(R.drawable.bg_address_item_selected)
                    holder.actionSetDefaultText.text = "默认地址"
                    holder.actionSetDefaultText.setTextColor(android.graphics.Color.parseColor("#999999"))
                    holder.actionSetDefaultText.isClickable = false
                    holder.actionCurrentTag.visibility = android.view.View.GONE
                }
                else -> {
                    // 普通地址
                    holder.itemView.setBackgroundResource(R.drawable.bg_address_item_unselected)
                    holder.actionSetDefaultText.text = "设为默认"
                    holder.actionSetDefaultText.setTextColor(android.graphics.Color.parseColor("#FF4C6B"))
                    holder.actionSetDefaultText.isClickable = true
                    holder.actionCurrentTag.visibility = android.view.View.GONE
                }
            }

            // item click: select address for checkout and close
            holder.itemView.setOnClickListener {
                try {
                    val display = "${holder.region.text} ${holder.detail.text}\n${holder.namePhone.text}"
                    addressBodyView.text = display
                    // 保存选中的地址ID到本地缓存
                    prefs.edit().putLong("selected_address_id", addr.id).apply()
                    // 更新当前选中的地址信息
                    currentSelectedAddress = addr
                    hasValidAddress = true
                    // 更新支付按钮状态
                    updatePayButtonState()
                    addressDialog?.dismiss()
                } catch (_: Exception) {}
            }

            holder.actionSetDefaultText.setOnClickListener {
                // 如果已经是默认地址，不执行设置操作
                if (addr.isDefault) {
                    return@setOnClickListener
                }
                try {
                    CoroutineScope(Dispatchers.IO).launch {
                        val success = setDefaultAddressOnServer(addr.id)
                        withContext(Dispatchers.Main) {
                            if (success) {
                                // 重新加载数据
                                refreshAddressList()
                                // 显示设置成功提示
                                showSuccessToast("设置成功")
                            } else {
                                UnifiedToast.showCenter(this@CheckoutActivity, "设置默认地址失败", ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    }
                } catch (e: Exception) { }
            }

            holder.actionDelete.setOnClickListener {
                try {
                    val dialog = Dialog(this@CheckoutActivity)
                    val view = LayoutInflater.from(this@CheckoutActivity).inflate(R.layout.dialog_delete_address, null)
                    dialog.setContentView(view)
                    val window = dialog.window
                    window?.setLayout(
                        (resources.displayMetrics.widthPixels * 0.85).toInt(),
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    window?.setBackgroundDrawableResource(android.R.color.transparent)
                    window?.setGravity(Gravity.CENTER)
                    dialog.setCancelable(false)

                    val btnCancel = view.findViewById<TextView>(R.id.btnCancelDelete)
                    val btnConfirm = view.findViewById<TextView>(R.id.btnConfirmDelete)

                    btnCancel.setOnClickListener { dialog.dismiss() }

                    btnConfirm.setOnClickListener {
                        dialog.dismiss()
                        CoroutineScope(Dispatchers.IO).launch {
                            val success = deleteAddressFromServer(addr.id)
                            withContext(Dispatchers.Main) {
                                if (success) {
                                    // 检查删除的是否是当前选中的地址
                                    val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                                    val selectedId = prefs.getLong("selected_address_id", -1L)
                                    if (addr.id == selectedId) {
                                        // 删除的是当前选中的地址，需要更新状态
                                        prefs.edit().remove("selected_address_id").apply()
                                        currentSelectedAddress = null
                                        hasValidAddress = false
                                        addressBodyView.text = "请选择收货地址 >"
                                        updatePayButtonState()
                                        showSuccessToast("删除成功")
                                    } else {
                                        showSuccessToast("删除成功")
                                    }
                                    refreshAddressList()
                                } else {
                                    UnifiedToast.showCenter(this@CheckoutActivity, "删除地址失败", ColorTheme.DARK_TRANSPARENT)
                                }
                            }
                        }
                    }
                    dialog.show()
                } catch (_: Exception) {}
            }

            holder.actionCopy.setOnClickListener {
                try {
                    val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    // 只复制详细地址和收货人信息，不重复省市区
                    val text = "${addr.fullAddress} ${addr.recipient} ${addr.phone}"
                    val clip = android.content.ClipData.newPlainText("address", text)
                    clipboard.setPrimaryClip(clip)
                    showSuccessToast("复制成功")
                } catch (_: Exception) {}
            }

            holder.actionEdit.setOnClickListener {
                try {
                    // 跳转到地址编辑页面，使用 startActivityForResult 以便编辑后刷新列表
                    val intent = Intent(this@CheckoutActivity, AddAddressActivity::class.java).apply {
                        putExtra(AddAddressActivity.EXTRA_IS_EDIT, true)
                        putExtra(AddAddressActivity.EXTRA_ADDRESS_ID, addr.id)
                    }
                    startActivityForResult(intent, REQUEST_ADDRESS_PICKER)
                    addressDialog?.dismiss()
                } catch (_: Exception) {}
            }
        }

        override fun getItemCount(): Int = addresses.size
    }

    /**
     * 显示设置成功提示（居中显示）
     */
    private fun showSuccessToast(message: String = "设置成功") {
        UnifiedToast.showCenter(this, message, ColorTheme.DARK_TRANSPARENT)
    }

    /**
     * 更新支付按钮状态
     * 当没有选择收货地址时，禁用按钮并显示提示
     */
    private fun updatePayButtonState() {
        try {
            val payBtn = findViewById<View>(R.id.payBtn)
            val payBtnLabel = findViewById<TextView>(R.id.payBtnLabel)

            if (hasValidAddress && currentSelectedAddress != null) {
                // 有有效地址，按钮可点击
                payBtn.isEnabled = true
                payBtn.isClickable = true
                payBtn.alpha = 1.0f
                payBtnLabel.text = "立即支付"
            } else {
                // 没有有效地址，按钮禁用
                payBtn.isEnabled = false
                payBtn.isClickable = false
                payBtn.alpha = 0.5f
                payBtnLabel.text = "请选择收货地址"
            }
        } catch (_: Exception) {}
    }

    /**
     * 刷新地址列表UI（带动画移动默认地址到顶部）
     */
    private fun refreshAddressList() {
        CoroutineScope(Dispatchers.IO).launch {
            val addresses = loadAddressesFromApi()
            withContext(Dispatchers.Main) {
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val selectedAddressId = prefs.getLong("selected_address_id", -1L)

                addressRecyclerView?.apply {
                    if (addresses.isEmpty()) {
                        visibility = View.GONE
                    } else {
                        visibility = View.VISIBLE

                        // 完全重建 adapter，确保样式正确刷新
                        adapter = AddressAdapter(addresses, selectedAddressId)
                    }
                }
            }
        }
    }

    // 辅助函数：查找当前默认地址的视图
    private fun findCurrentDefaultView(container: LinearLayout): View? {
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            val actionSetDefault = child.findViewById<TextView>(R.id.actionSetDefaultText)
            if (actionSetDefault != null && actionSetDefault.text == "默认地址") {
                return child
            }
        }
        return null
    }

    // 辅助函数：使用动画交换两个视图的位置
    private fun swapViewsWithAnimation(container: LinearLayout, view1: View, view2: View, onComplete: () -> Unit) {
        val index1 = container.indexOfChild(view1)
        val index2 = container.indexOfChild(view2)

        if (index1 < 0 || index2 < 0 || index1 == index2) {
            onComplete()
            return
        }

        // 先更新UI状态（将view2设为默认，view1设为非默认）
        updateDefaultState(view2, true)
        updateDefaultState(view1, false)

        // 记录位置
        val location1 = IntArray(2)
        val location2 = IntArray(2)
        view1.getLocationOnScreen(location1)
        view2.getLocationOnScreen(location2)

        val deltaY = location1[1] - location2[1]

        // 视图1向上移动到视图2的位置
        view1.animate()
            .translationY(-deltaY.toFloat())
            .setDuration(150)
            .start()

        // 视图2向下移动到视图1的位置
        view2.animate()
            .translationY(deltaY.toFloat())
            .setDuration(150)
            .withEndAction {
                // 动画完成后重置位置并交换
                view1.translationY = 0f
                view2.translationY = 0f

                // 交换视图位置
                container.removeView(view1)
                container.removeView(view2)

                // 确保按正确的顺序插入
                if (index1 < index2) {
                    container.addView(view2, index1)
                    container.addView(view1, index2)
                } else {
                    container.addView(view1, index2)
                    container.addView(view2, index1)
                }

                // 更新动画效果
                view1.alpha = 0f
                view2.alpha = 0f

                view1.animate().alpha(1f).setDuration(100).start()
                view2.animate().alpha(1f).setDuration(100).withEndAction {
                    onComplete()
                }.start()
            }
            .start()
    }

    // 辅助函数：更新地址项的默认状态UI
    private fun updateDefaultState(view: View, isDefault: Boolean) {
        val actionSetDefaultText = view.findViewById<TextView>(R.id.actionSetDefaultText)
        if (isDefault) {
            view.setBackgroundResource(R.drawable.bg_address_item_selected)
            actionSetDefaultText.text = "默认地址"
            actionSetDefaultText.setTextColor(android.graphics.Color.parseColor("#999999"))
        } else {
            view.setBackgroundResource(R.drawable.bg_address_item_unselected)
            actionSetDefaultText.text = "设为默认"
            actionSetDefaultText.setTextColor(android.graphics.Color.parseColor("#FF4C6B"))
        }
    }

    /**
     * 加载并显示默认地址（初始化时调用）
     * 改进：验证缓存的地址ID是否属于当前用户，防止使用上一个用户的地址
     * @param silentMode 静默模式，为true时不显示Toast提示
     */
    private fun loadAndDisplayDefaultAddress(silentMode: Boolean = false) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val addresses = loadAddressesFromApi()
                withContext(Dispatchers.Main) {
                    if (addresses.isNotEmpty()) {
                        // 优先使用用户之前选择的地址
                        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                        val cachedAddressId = prefs.getLong("selected_address_id", -1L)

                        // 验证缓存的地址ID是否存在于当前用户的地址列表中
                        var validAddress: AddressResponse? = null
                        if (cachedAddressId > 0) {
                            validAddress = addresses.find { it.id == cachedAddressId }
                        }

                        // 如果缓存的地址无效（不存在或不属于当前用户），清除缓存
                        if (validAddress == null) {
                            // 尝试获取默认地址
                            validAddress = addresses.find { it.isDefault }
                            // 如果没有默认地址，使用第一个地址
                            if (validAddress == null) {
                                validAddress = addresses.firstOrNull()
                            }
                            // 重要：清除无效的缓存地址ID
                            prefs.edit().remove("selected_address_id").apply()
                            // 提示用户需要重新选择地址（静默模式下不显示）
                            if (!silentMode) {
                                runOnUiThread {
                                    UnifiedToast.showCenter(this@CheckoutActivity, "请选择收货地址", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                                }
                            }
                        }

                        validAddress?.let { addr ->
                            // 构建地区显示文本
                            val regionText = buildString {
                                addr.province?.takeIf { it.isNotEmpty() }?.let { append(it) }
                                addr.city?.takeIf { it.isNotEmpty() }?.let {
                                    if (isNotEmpty()) append(" ")
                                    append(it)
                                }
                                addr.district?.takeIf { it.isNotEmpty() }?.let {
                                    if (isNotEmpty()) append(" ")
                                    append(it)
                                }
                            }
                            // 使用单独的详细地址字段，避免与省市区重复
                            val detailText = addr.address ?: addr.fullAddress
                            val displayText = "$regionText $detailText\n${addr.recipient} ${addr.phone}"
                            addressBodyView.text = displayText

                            // 更新当前选中的地址信息
                            currentSelectedAddress = addr
                            hasValidAddress = true

                            // 保存有效的地址ID
                            prefs.edit().putLong("selected_address_id", addr.id).apply()
                        } ?: run {
                            // 没有有效地址
                            addressBodyView.text = "请选择收货地址 >"
                            currentSelectedAddress = null
                            hasValidAddress = false
                        }

                        // 更新支付按钮状态
                        updatePayButtonState()
                    } else {
                        // 没有地址列表，清空本地缓存
                        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                        prefs.edit().remove("selected_address_id").apply()
                        currentSelectedAddress = null
                        hasValidAddress = false
                        addressBodyView.text = "请选择收货地址 >"
                        // 更新支付按钮状态
                        updatePayButtonState()
                    }
                }
            } catch (e: Exception) {
                Log.e("CheckoutActivity", "loadAndDisplayDefaultAddress failed", e)
                // 发生错误时，清空地址状态
                withContext(Dispatchers.Main) {
                    val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                    prefs.edit().remove("selected_address_id").apply()
                    currentSelectedAddress = null
                    hasValidAddress = false
                    addressBodyView.text = "请选择收货地址 >"
                    updatePayButtonState()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 每次页面恢复时，重新验证地址状态
        // 防止用户在其他地方删除了当前选中的地址
        // 不显示提示，避免干扰用户
        loadAndDisplayDefaultAddress(silentMode = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_checkout)

        // 设置状态栏图标为深色（用于浅色背景）
        try {
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        // Handle result from AddressPickerActivity (onActivityResult implemented below)
        findViewById<View>(R.id.checkoutBackBtn).setOnClickListener { finish() }
        productContainer = findViewById(R.id.productContainer)
        payBtnLabel = findViewById(R.id.payBtnLabel)
        payBtnAmount = findViewById(R.id.payBtnAmount)
        paymentRowAlipay = findViewById(R.id.paymentRowAlipay)
        paymentRowWeChat = findViewById(R.id.paymentRowWeChat)
        paymentCheckboxAlipay = findViewById(R.id.paymentCheckboxAlipay)
        paymentCheckboxWeChat = findViewById(R.id.paymentCheckboxWeChat)
        paymentStatusView = findViewById(R.id.paymentStatusView)

        // 设置滚动监听：当支付方式面板出现在可视区域时隐藏悬浮条
        val checkoutScroll = findViewById<androidx.core.widget.NestedScrollView>(R.id.checkoutScroll)
        val paymentMethods = findViewById<View>(R.id.paymentMethods)

        checkoutScroll.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            try {
                val scrollViewHeight = checkoutScroll.height
                val paymentMethodsLocation = IntArray(2)
                paymentMethods.getLocationOnScreen(paymentMethodsLocation)
                val paymentMethodsTop = paymentMethodsLocation[1]
                val paymentMethodsBottom = paymentMethodsTop + paymentMethods.height

                // 计算支付方式面板顶部相对于scrollView的位置
                val scrollViewLocation = IntArray(2)
                checkoutScroll.getLocationOnScreen(scrollViewLocation)
                val scrollViewTop = scrollViewLocation[1]
                val scrollViewBottom = scrollViewTop + scrollViewHeight

                // 判断支付方式面板是否在可视区域内（至少有一部分在scrollView内）
                val isPaymentInView = paymentMethodsBottom > scrollViewTop && paymentMethodsTop < scrollViewBottom

                if (isPaymentInView) {
                    // 支付方式面板在可视区域内，隐藏悬浮条
                    paymentStatusView.visibility = View.GONE
                } else {
                    // 支付方式面板不在可视区域内，显示悬浮条
                    paymentStatusView.visibility = View.VISIBLE
                }
            } catch (_: Exception) {}
        }

        // 支付方式选择
        fun updatePaymentSelection() {
            try {
                val paymentName = if (selectedPayment == "ALIPAY") "支付宝" else "微信支付"
                // 更新悬浮提示文字
                paymentStatusView.text = "$paymentName"

                if (selectedPayment == "ALIPAY") {
                    paymentCheckboxAlipay.setImageResource(com.tiktok.android_app.R.drawable.checkbox_circle_checked)
                    paymentCheckboxWeChat.setImageResource(com.tiktok.android_app.R.drawable.checkbox_circle_unchecked)
                } else {
                    paymentCheckboxAlipay.setImageResource(com.tiktok.android_app.R.drawable.checkbox_circle_unchecked)
                    paymentCheckboxWeChat.setImageResource(com.tiktok.android_app.R.drawable.checkbox_circle_checked)
                }
            } catch (_: Exception) {}
        }
        updatePaymentSelection()

        paymentRowAlipay.setOnClickListener {
            selectedPayment = "ALIPAY"
            updatePaymentSelection()
        }
        paymentRowWeChat.setOnClickListener {
            selectedPayment = "WECHAT"
            updatePaymentSelection()
        }
        productTotalLabel = findViewById(R.id.productTotalLabel)
        productTotalCount = findViewById(R.id.productTotalCount)
        remarkRow = findViewById(R.id.remarkRow)
        valueRemark = findViewById(R.id.valueRemark)
        valueCoupon = findViewById(R.id.valueCoupon)
        couponDiscountRow = findViewById(R.id.couponDiscountRow)
        dividerLine = findViewById(R.id.dividerLine)
        couponDiscountAmount = findViewById(R.id.couponDiscountAmount)
        productFinalPrice = findViewById(R.id.productFinalPrice)

        // 优惠券点击事件
        findViewById<View>(R.id.couponRow).setOnClickListener {
            val intent = Intent(this, CouponSelectActivity::class.java)
            intent.putExtra(CouponSelectActivity.EXTRA_ORDER_AMOUNT, orderTotalAmount)
            selectedCouponId?.let { intent.putExtra(CouponSelectActivity.EXTRA_SELECTED_COUPON_ID, it) }
            startActivityForResult(intent, REQUEST_COUPON_SELECT)
        }

        // parse items passed from CartActivity
        val itemsJson = intent.getStringExtra("checkout_items") ?: "[]"

        // 调试日志：打印原始 JSON
        android.util.Log.d("CheckoutActivity", "原始 checkout_items JSON: $itemsJson")

        try {
            val arr = JSONArray(itemsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optLong("id", 0L)

                // 打印每个字段的原始值
                val skuIdRaw = obj.opt("skuId")
                val productIdRaw = obj.opt("productId")
                android.util.Log.d("CheckoutActivity", "结算项[$i] 原始值: skuId=$skuIdRaw (${skuIdRaw?.javaClass?.simpleName}), productId=$productIdRaw (${productIdRaw?.javaClass?.simpleName})")

                // 正确处理 skuId：null 应该保持为 null，不能转换为 0
                val skuId: Long? = when (skuIdRaw) {
                    is Number -> skuIdRaw.toLong()
                    is String -> skuIdRaw.toLongOrNull() ?: null
                    else -> null
                }

                // 正确处理 productId：null 应该保持为 null，不能转换为 0
                val productId: Long? = when (productIdRaw) {
                    is Number -> productIdRaw.toLong()
                    is String -> productIdRaw.toLongOrNull()
                    else -> null
                }

                val quantity = obj.optInt("quantity", 1)
                val price = obj.optString("price", "¥0")
                val productName = obj.optString("productName", "商品")
                val storeName = obj.optString("storeName", "店铺")
                val imageUrl = obj.optString("imageUrl", "")
                val spec = obj.optString("spec", "")

                // 调试日志：打印解析结果
                android.util.Log.d("CheckoutActivity", "解析结算项[$i]: id=$id, skuId=$skuId, productId=$productId, productName=$productName, quantity=$quantity")

                // skuId 和 productId 可以为 null（无规格商品）
                val ci = com.tiktok.android_app.CartItem(id, skuId, productId, null, storeName, null, imageUrl, productName, spec, price, quantity, selected = true)
                checkoutItems.add(ci)
            }
        } catch (e: Exception) {
            android.util.Log.e("CheckoutActivity", "解析结算商品数据失败", e)
            // fallback to empty
        }

        renderItems()
        updateTotals()
        loadAvailableCouponCount()

        // address panel: open bottom-sheet to manage/select addresses
        try {
            val addressPanel = findViewById<View>(R.id.addressPanel)
            addressBodyView = findViewById<TextView>(R.id.addressBody)

            // 初始化时加载默认地址并显示
            loadAndDisplayDefaultAddress()

            addressPanel.setOnClickListener {
                try {
                    // 隐藏悬浮提示
                    paymentStatusView.visibility = View.GONE

                    addressDialog = com.google.android.material.bottomsheet.BottomSheetDialog(this, R.style.TransparentBottomSheetDialog)
                    val sheetView = layoutInflater.inflate(R.layout.bottom_sheet_address, null)
                    addressRecyclerView = sheetView.findViewById(R.id.addressesList)
                    val addBtn = sheetView.findViewById<View>(R.id.addAddressBtn)
                    val loadingView = sheetView.findViewById<View>(R.id.addressLoadingView)

                    // 显示加载状态
                    loadingView.visibility = android.view.View.VISIBLE
                    addressRecyclerView?.visibility = android.view.View.GONE

                    // 异步加载地址
                    CoroutineScope(Dispatchers.IO).launch {
                        val addresses = loadAddressesFromApi()
                        withContext(Dispatchers.Main) {
                            loadingView.visibility = android.view.View.GONE
                            if (addresses.isNotEmpty()) {
                                addressRecyclerView?.visibility = android.view.View.VISIBLE
                            } else {
                                addressRecyclerView?.visibility = android.view.View.VISIBLE
                            }
                            // 设置 RecyclerView
                            addressRecyclerView?.apply {
                                layoutManager = LinearLayoutManager(this@CheckoutActivity)
                                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                                val selectedAddressId = prefs.getLong("selected_address_id", -1L)
                                // 完全重建 adapter，确保样式正确刷新
                                adapter = AddressAdapter(addresses, selectedAddressId)
                            }
                        }
                    }

                    addBtn.setOnClickListener {
                        try {
                            // 跳转到新建地址页面
                            val intent = Intent(this, AddAddressActivity::class.java)
                            startActivityForResult(intent, REQUEST_ADDRESS_PICKER)
                            addressDialog?.dismiss()
                        } catch (e: Exception) {
                            // Fallback: 提示用户使用正式添加地址页面
                            try {
                                com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                                    .setTitle("添加地址")
                                    .setMessage("请前往\"我的收货地址\"页面添加新地址")
                                    .setPositiveButton("确定", null)
                                    .show()
                            } catch (_: Exception) {}
                        }
                    }

                    addressDialog?.setOnDismissListener {
                        // 面板消失时恢复悬浮提示
                        paymentStatusView.visibility = View.VISIBLE
                    }

                    addressDialog?.setContentView(sheetView)
                    addressDialog?.show()
                    try { addressDialog?.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)) } catch (_: Exception) {}
                    try {
                        val outer = addressDialog?.findViewById<android.widget.FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
                        if (outer != null) {
                            try { outer.setBackgroundResource(android.R.color.transparent) } catch (_: Exception) {}
                            try { outer.setPadding(0, 0, 0, 0) } catch (_: Exception) {}
                            val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(outer)
                            try { behavior.isDraggable = true } catch (_: Exception) {}
                            try { behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED } catch (_: Exception) {}
                        }
                    } catch (_: Exception) {}
                } catch (e: Exception) { }
            }
        } catch (_: Exception) {}

        // pay button: create order and initiate payment
        // 改进：使用双重验证，确保地址有效
        findViewById<View>(R.id.payBtn).setOnClickListener {
            val prefs: SharedPreferences = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val userIdStr = prefs.getString("user_id", "") ?: ""
            val userId = userIdStr.toLongOrNull() ?: 0L
            if (userId == 0L) {
                UnifiedToast.showCenter(this, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            if (checkoutItems.isEmpty()) {
                UnifiedToast.showCenter(this, "无可结算商品", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 双重验证：检查内存中的地址状态和本地缓存的地址ID
            val selectedAddressId = prefs.getLong("selected_address_id", -1L)
            if (selectedAddressId <= 0 || !hasValidAddress || currentSelectedAddress == null) {
                // 没有选择收货地址
                UnifiedToast.showCenter(this, "请选择收货地址", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                // 更新支付按钮状态
                hasValidAddress = false
                updatePayButtonState()
                return@setOnClickListener
            }

            // 验证当前选中的地址ID与缓存的地址ID是否一致，防止数据不一致
            if (currentSelectedAddress?.id != selectedAddressId) {
                UnifiedToast.showCenter(this, "收货地址信息已过期，请重新选择", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                hasValidAddress = false
                updatePayButtonState()
                return@setOnClickListener
            }

            // 根据选择的支付方式进行支付
            when (selectedPayment) {
                "ALIPAY" -> {
                    // 支付宝支付
                    initiateAlipayPayment(userId)
                }
                "WECHAT" -> {
                    // 微信支付（暂未实现，显示提示）
                    UnifiedToast.showCenter(this, "微信支付功能开发中，敬请期待", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
                else -> {
                    UnifiedToast.showCenter(this, "请选择支付方式", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            }
        }

        // remark input: open bottom sheet to edit remark, store locally on page
        remarkRow.setOnClickListener {
            try {
                // 隐藏悬浮提示
                paymentStatusView.visibility = View.GONE

                val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this, R.style.TransparentBottomSheetDialog)
                val sheetView = layoutInflater.inflate(R.layout.bottom_sheet_remark, null)
                val edit = sheetView.findViewById<EditText>(R.id.remarkEdit)
                val counter = sheetView.findViewById<TextView>(R.id.remarkCounter)
                val submit = sheetView.findViewById<View>(R.id.remarkSubmit)

                val current = if (remarkText.isBlank()) {
                    val v = valueRemark.text.toString()
                    if (v == "无备注") "" else v
                } else remarkText
                edit.setText(current)
                edit.setSelection(edit.text.length)
                edit.filters = arrayOf(InputFilter.LengthFilter(200))
                counter.text = "${edit.text.length}/200"

                edit.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        counter.text = "${s?.length ?: 0}/200"
                    }
                    override fun afterTextChanged(s: Editable?) {}
                })

                submit.setOnClickListener {
                    remarkText = edit.text.toString().trim()
                    valueRemark.text = if (remarkText.isBlank()) "无备注" else remarkText
                    dialog.dismiss()
                }

                dialog.setOnDismissListener {
                    // 面板消失时恢复悬浮提示
                    paymentStatusView.visibility = View.VISIBLE
                }

                dialog.setContentView(sheetView)
                dialog.show()
                // make dialog window transparent so only the XML panel's rounded bg is visible
                try {
                    dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
                } catch (_: Exception) {}
                // ensure the outer design_bottom_sheet has no background/padding that would show a rectangle
                try {
                    val outer = dialog.findViewById<android.widget.FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
                    if (outer != null) {
                        try { outer.setBackgroundResource(android.R.color.transparent) } catch (_: Exception) {}
                        try { outer.background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT) } catch (_: Exception) {}
                        try { outer.setPadding(0, 0, 0, 0) } catch (_: Exception) {}
                        try { outer.clipToPadding = false } catch (_: Exception) {}
                        try { outer.elevation = 0f } catch (_: Exception) {}
                        // also clear parent's background if present
                        try {
                            val parent = outer.parent
                            if (parent is android.view.View) {
                                try { parent.setBackgroundResource(android.R.color.transparent) } catch (_: Exception) {}
                                try { parent.background = android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT) } catch (_: Exception) {}
                            }
                        } catch (_: Exception) {}
                    }
                } catch (_: Exception) {}
                // ensure keyboard causes the sheet to resize and the sheet expands when EditText focuses
                try {
                    dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                } catch (_: Exception) {}
                try {
                    val outer = dialog.findViewById<android.widget.FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
                    if (outer != null) {
                        try {
                            val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(outer)
                            try { behavior.isDraggable = true } catch (_: Exception) {}
                            try { behavior.isHideable = false } catch (_: Exception) {}
                            try { behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED } catch (_: Exception) {}
                            // expand when edit gains focus or is clicked
                            try {
                                edit.setOnFocusChangeListener { _, hasFocus ->
                                    if (hasFocus) {
                                        try { behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED } catch (_: Exception) {}
                                    }
                                }
                                edit.setOnClickListener {
                                    try { behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED } catch (_: Exception) {}
                                }
                            } catch (_: Exception) {}
                        } catch (_: Exception) {}
                    }
                } catch (_: Exception) {}
            } catch (e: Exception) {
                try { UnifiedToast.showError(this, "无法编辑备注：${e.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) } catch (_: Exception) {}
            }
        }
    }

    /**
     * 发起支付宝支付
     */
    private fun initiateAlipayPayment(userId: Long) {
        // 构建订单项
        // 重要：使用 itemType 明确标识是 SKU 商品还是无规格商品
        val orderItems = checkoutItems.mapNotNull { item ->
            Log.d("CheckoutActivity", "处理订单项: skuId=${item.skuId}, productId=${item.productId}, productName=${item.productName}")

            if (item.skuId != null && item.skuId > 0L) {
                // 有规格商品：使用 skuId
                Log.d("CheckoutActivity", "创建SKU订单项: skuId=${item.skuId}, quantity=${item.quantity}")
                CreateOrderItem(
                    skuId = item.skuId,
                    productId = null,
                    quantity = item.quantity,
                    itemType = ItemType.SKU
                )
            } else if (item.productId != null && item.productId > 0L) {
                // 无规格商品：使用 productId
                Log.d("CheckoutActivity", "创建商品订单项: productId=${item.productId}, quantity=${item.quantity}")
                CreateOrderItem(
                    skuId = null,
                    productId = item.productId,
                    quantity = item.quantity,
                    itemType = ItemType.PRODUCT
                )
            } else {
                Log.e("CheckoutActivity", "商品 ${item.productName} 缺少有效的skuId和productId")
                null
            }
        }

        // 调试日志：打印所有订单项
        Log.d("CheckoutActivity", "最终订单项列表: ${orderItems.map { "type=${it.itemType}, skuId=${it.skuId}, productId=${it.productId}, quantity=${it.quantity}" }}")

        // 检查是否有无效的商品
        if (orderItems.isEmpty()) {
            UnifiedToast.showErrorCenter(this@CheckoutActivity, "无法创建订单：商品信息不完整", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 调试日志
        Log.d("CheckoutActivity", "创建订单项: ${orderItems.map { "skuId=${it.skuId}, quantity=${it.quantity}" }}")

        // 获取用户选择的收货地址ID
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val shippingAddressId = prefs.getLong("selected_address_id", -1L).takeIf { it > 0 }

        val req = CreateOrderRequest(
            userId = userId,
            shippingAddressId = shippingAddressId,
            paymentMethod = selectedPayment,
            fromCart = true,
            items = orderItems,
            remark = remarkText,
            couponId = selectedCouponId
        )

        api.createOrder(req).enqueue(object : Callback<Map<String, Any>> {
            override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                val body = response.body()
                val orderId = (body?.get("orderId") as? Double)?.toLong() ?: 0L
                val orderNo = body?.get("orderNo") as? String ?: ""
                val expireAtStr = body?.get("expireAt") as? String ?: ""

                if (orderId > 0L) {
                    Log.d("CheckoutActivity", "订单创建成功: orderId=$orderId, orderNo=$orderNo")

                    // 计算订单总金额（减去优惠券）
                    var totalAmount = 0.0
                    for (item in checkoutItems) {
                        val num = item.price.replace("¥", "").replace(",", "").trim()
                        val price = num.toDoubleOrNull() ?: 0.0
                        totalAmount += price * item.quantity
                    }
                    // 减去优惠券金额
                    totalAmount = maxOf(0.0, totalAmount - selectedCouponDiscount)

                    // 简化逻辑：始终使用订单号作为商品描述
                    val subject = orderNo.ifEmpty { "商城订单" }
                    val bodyDesc = "商城订单"

                    // 使用统一的支付管理器发起支付
                    PaymentManager.pay(this@CheckoutActivity, orderId, orderNo, totalAmount, selectedPayment,
                        object : PaymentManager.PaymentCallback {
                            override fun onPaymentSuccess(orderId: Long, orderNo: String) {
                                // 调用后端接口确认支付成功，将冻结的优惠券标记为已使用
                                api.confirmPayment(orderId).enqueue(object : Callback<Map<String, Any>> {
                                    override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                                        android.util.Log.d("CheckoutActivity", "确认支付成功回调: orderId=$orderId, response=$response")
                                    }
                                    override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                                        android.util.Log.e("CheckoutActivity", "确认支付失败: ${t.message}")
                                    }
                                })

                                // 计算订单总金额（减去优惠券）
                                var totalAmount = 0.0
                                for (item in checkoutItems) {
                                    val num = item.price.replace("¥", "").replace(",", "").trim()
                                    val price = num.toDoubleOrNull() ?: 0.0
                                    totalAmount += price * item.quantity
                                }
                                // 减去优惠券金额
                                val actualPayAmount = maxOf(0.0, totalAmount - selectedCouponDiscount)
                                val totalAmountStr = String.format("¥%.2f", actualPayAmount)

                                // 获取当前时间作为支付时间
                                val currentTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                                    .format(java.util.Date())

                                // 跳转到订单详情页面
                                val intent = Intent(this@CheckoutActivity, OrderDetailActivity::class.java).apply {
                                    putExtra(OrderDetailActivity.EXTRA_ORDER_ID, orderId)
                                    putExtra(OrderDetailActivity.EXTRA_ORDER_NO, orderNo)
                                    putExtra(OrderDetailActivity.EXTRA_PAYMENT_AMOUNT, totalAmountStr)
                                    putExtra(OrderDetailActivity.EXTRA_PAYMENT_METHOD, selectedPayment)
                                    putExtra(OrderDetailActivity.EXTRA_PAYMENT_TIME, currentTime)
                                }
                                startActivity(intent)
                                finish()
                            }

                            override fun onPaymentPending(orderId: Long, orderNo: String) {
                                // 用户取消支付，订单已保存
                                PaymentManager.showPaymentCancelledToast(this@CheckoutActivity, orderNo)
                                setResult(Activity.RESULT_OK)
                                finish()
                            }

                            override fun onPaymentFailed(orderId: Long, orderNo: String, errorMessage: String) {
                                // 支付失败，订单已保存
                                PaymentManager.showPaymentCancelledToast(this@CheckoutActivity, orderNo)
                                setResult(Activity.RESULT_OK)
                                finish()
                            }

                            override fun onPaymentError(orderId: Long, error: String) {
                                // 支付异常，订单已保存
                                PaymentManager.showPaymentCancelledToast(this@CheckoutActivity)
                                setResult(Activity.RESULT_OK)
                                finish()
                            }

                            override fun onPaymentOrderExists(orderId: Long, orderNo: String, tradeNo: String) {
                                // 订单已存在于支付宝，提示用户
                                UnifiedToast.showCenter(this@CheckoutActivity,
                                    "订单支付处理中，请稍后刷新查看",
                                    com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                                setResult(Activity.RESULT_OK)
                                finish()
                            }
                        }
                    )
                } else {
                    UnifiedToast.showErrorCenter(this@CheckoutActivity, "创建订单失败", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                UnifiedToast.showErrorCenter(this@CheckoutActivity, "创建订单失败：${t.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    private fun renderItems() {
        val inflater = LayoutInflater.from(this)
        productContainer.removeAllViews()
        for (item in checkoutItems) {
            val v = inflater.inflate(R.layout.item_cart_product, productContainer, false)
            // bind minimal fields and hide interactive parts
            try {
                val shopName = v.findViewById<TextView>(R.id.itemShopName)
                val image = v.findViewById<ImageView>(R.id.itemProductImage)
                val name = v.findViewById<TextView>(R.id.itemProductName)
                val spec = v.findViewById<TextView>(R.id.itemProductSpec)
                val price = v.findViewById<TextView>(R.id.itemProductPrice)
                val qty = v.findViewById<TextView>(R.id.itemProductNameQty)
                val checkbox = v.findViewById<ImageView>(R.id.itemCheckbox)
                val minus = v.findViewById<View>(R.id.itemQtyMinus)
                val plus = v.findViewById<View>(R.id.itemQtyPlus)

                shopName.text = item.storeName
                name.text = item.productName
                spec.text = item.spec
                price.text = item.price
                qty.text = "×${item.quantity}"
                checkbox.visibility = View.GONE
                minus.visibility = View.GONE
                plus.visibility = View.GONE
                if (!item.imageUrl.isNullOrBlank()) {
                    try { ImageLoader.loadImage(this, item.imageUrl, image) } catch (_: Exception) { image.setImageResource(R.drawable.goods) }
                } else {
                    image.setImageResource(R.drawable.goods)
                }
            } catch (_: Exception) {}
            productContainer.addView(v)
        }
    }

    private fun updateTotals() {
        var total = 0.0
        var totalQuantity = 0
        for (it in checkoutItems) {
            val num = it.price.replace("¥", "").replace(",", "").trim()
            val v = num.toDoubleOrNull() ?: 0.0
            total += v * it.quantity
            totalQuantity += it.quantity
        }
        orderTotalAmount = total

        val totalText = if (total % 1.0 == 0.0) "¥${total.toLong()}" else String.format("¥%.2f", total)
        val finalAmount = (total - selectedCouponDiscount).coerceAtLeast(0.0)
        val finalText = if (finalAmount % 1.0 == 0.0) "¥${finalAmount.toLong()}" else String.format("¥%.2f", finalAmount)

        try {
            payBtnLabel.text = "立即支付"
            payBtnAmount.text = finalText
        } catch (_: Exception) {}

        // update product total panel
        try {
            productTotalLabel.text = "合计"
            productTotalCount.text = " 共${totalQuantity}件商品"

            // 显示/隐藏优惠券折扣行和分割线
            if (selectedCouponDiscount > 0) {
                couponDiscountRow.visibility = View.VISIBLE
                dividerLine.visibility = View.VISIBLE
                couponDiscountAmount.text = "-¥${if (selectedCouponDiscount % 1.0 == 0.0) selectedCouponDiscount.toLong() else String.format("%.2f", selectedCouponDiscount)}"
            } else {
                couponDiscountRow.visibility = View.GONE
                dividerLine.visibility = View.GONE
            }

            productFinalPrice.text = finalText
        } catch (_: Exception) {}
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == Activity.RESULT_OK) {
            when (requestCode) {
                REQUEST_ADDRESS_PICKER -> {
                    // 从地址添加/编辑页面返回，刷新地址列表和显示
                    // 使用静默模式，避免不必要的提示
                    loadAndDisplayDefaultAddress(silentMode = true)
                    // 同时刷新底部地址列表（如果面板正在显示）
                    refreshAddressList()
                }
                REQUEST_COUPON_SELECT -> {
                    val couponId = data?.getLongExtra(CouponSelectActivity.EXTRA_SELECTED_COUPON_ID, -1L) ?: -1L
                    if (couponId > 0) {
                        selectedCouponId = couponId
                        // 计算优惠金额（从已加载的优惠券中获取）
                        // 这里需要从API重新获取优惠券信息来获取优惠金额
                        loadCouponDiscount(couponId)
                    } else {
                        // 取消选择
                        selectedCouponId = null
                        selectedCouponDiscount = 0.0
                        // 重新加载可用优惠券数量
                        loadAvailableCouponCount()
                        updateTotals()
                    }
                }
            }
        } else if (resultCode == Activity.RESULT_CANCELED) {
            // 用户取消操作，不做处理
        }
    }

    private fun loadCouponDiscount(couponId: Long) {
        val api = com.tiktok.android_app.network.ApiClient.getCouponApi()
        api.getAvailableCoupons(orderTotalAmount).enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.UserCoupon>>> {
            override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.UserCoupon>>>, response: Response<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.UserCoupon>>>) {
                if (response.isSuccessful && response.body()?.code == 200) {
                    val coupons = response.body()?.data ?: emptyList()
                    val selected = coupons.find { it.id == couponId }
                    if (selected != null) {
                        // 计算实际减免金额
                        selectedCouponDiscount = calculateActualDiscount(selected, orderTotalAmount)
                        valueCoupon.text = "-¥${selectedCouponDiscount.toInt()} ${selected.couponName}"
                        updateTotals()
                    } else {
                        selectedCouponId = null
                        selectedCouponDiscount = 0.0
                        // 重新加载可用优惠券数量
                        loadAvailableCouponCount()
                        updateTotals()
                    }
                }
            }

            override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.UserCoupon>>>, t: Throwable) {
                selectedCouponId = null
                selectedCouponDiscount = 0.0
                // 重新加载可用优惠券数量
                loadAvailableCouponCount()
                updateTotals()
            }
        })
    }

    /**
     * 计算优惠券的实际减免金额
     * - 满减券：直接使用 discountValue
     * - 折扣券：订单金额 × (1 - 折扣率)，有上限时不能超过 maxDiscountAmount
     */
    private fun calculateActualDiscount(coupon: com.tiktok.android_app.model.UserCoupon, orderAmount: Double): Double {
        return if (coupon.couponType == "DISCOUNT") {
            // 折扣券：discountValue 是折扣率（如 0.8 表示打8折）
            val discountRate = 1 - coupon.discountValue  // 折扣率（8折 = 减免20%）
            var calculatedDiscount = orderAmount * discountRate
            // 如果有上限，取较小值
            if (coupon.maxDiscountAmount != null && coupon.maxDiscountAmount > 0) {
                calculatedDiscount = minOf(calculatedDiscount, coupon.maxDiscountAmount)
            }
            calculatedDiscount
        } else {
            // 满减券：直接使用 discountValue
            coupon.discountValue
        }
    }

    /**
     * 加载可用优惠券数量
     */
    private fun loadAvailableCouponCount() {
        val api = com.tiktok.android_app.network.ApiClient.getCouponApi()
        api.getAvailableCoupons(orderTotalAmount).enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.UserCoupon>>> {
            override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.UserCoupon>>>, response: Response<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.UserCoupon>>>) {
                if (response.isSuccessful && response.body()?.code == 200) {
                    val coupons = response.body()?.data ?: emptyList()
                    val availableCount = coupons.count { it.isUsable }
                    runOnUiThread {
                        valueCoupon.text = if (availableCount > 0) {
                            "${availableCount}张可用优惠券"
                        } else {
                            "暂无可用优惠券"
                        }
                    }
                }
            }

            override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.UserCoupon>>>, t: Throwable) {
                // 静默失败，不显示错误提示
            }
        })
    }
}

