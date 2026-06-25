package com.tiktok.android_app

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.network.AddressResponse
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.utils.UnifiedToast
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.tiktok.android_app.utils.ColorTheme
import kotlinx.coroutines.*

/**
 * 收货地址列表页面
 * 显示用户的所有收货地址，支持删除、设置默认等操作
 */
class AddressListActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyView: LinearLayout
    private lateinit var addButton: FloatingActionButton

    private var addressAdapter: AddressAdapter? = null
    private var addresses: MutableList<AddressResponse> = mutableListOf()

    companion object {
        private const val TAG = "AddressListActivity"
        const val RESULT_ADDRESS = "result_address"
        const val RESULT_ADDRESS_ID = "result_address_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_address_list)

        // 设置状态栏图标为黑色（浅色模式）
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        // 兼容方式设置状态栏图标为黑色
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        initViews()
        loadAddresses()
    }

    private fun initViews() {
        // Back button
        try {
            findViewById<View>(R.id.address_back).setOnClickListener { finish() }
        } catch (_: Exception) {}

        recyclerView = findViewById(R.id.address_recycler_view)
        progressBar = findViewById(R.id.address_progress)
        emptyView = findViewById(R.id.address_empty_view)
        addButton = findViewById(R.id.address_add_button)

        recyclerView.layoutManager = LinearLayoutManager(this)
        addressAdapter = AddressAdapter(addresses) { address ->
            // 点击地址项
            onAddressClicked(address)
        }.apply {
            setOnSetDefaultListener { address ->
                // 设置默认
                setDefaultAddress(address)
            }
            setOnDeleteListener { address ->
                // 删除地址
                confirmDeleteAddress(address)
            }
        }
        recyclerView.adapter = addressAdapter

        // 添加新地址按钮
        addButton.setOnClickListener {
            // 跳转到地图选址页面
            val intent = Intent(this, AddressPickerActivity::class.java)
            startActivity(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        // 每次返回页面时刷新列表
        loadAddresses()
    }

    /**
     * 加载收货地址列表
     */
    private fun loadAddresses() {
        Log.d(TAG, "loadAddresses: 开始加载地址")
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val userId = getCurrentUserId()
                Log.d(TAG, "loadAddresses: userId=$userId")
                if (userId == 0L) {
                    withContext(Dispatchers.Main) {
                        Log.w(TAG, "loadAddresses: 用户未登录")
                        UnifiedToast.showCenter(this@AddressListActivity, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                        finish()
                    }
                    return@launch
                }

                val api = ApiClient.createService(UserApiService::class.java)
                Log.d(TAG, "loadAddresses: 开始调用 API")
                val response = api.getAddresses()
                Log.d(TAG, "loadAddresses: API响应 code=${response.code()}, isSuccessful=${response.isSuccessful}")

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body()?.code == 200) {
                        val data = response.body()?.data
                        Log.d(TAG, "加载地址数据: ${data?.size} 条")
                        if (data != null) {
                            addresses.clear()
                            addresses.addAll(data)
                            Log.d(TAG, "addresses 数量: ${addresses.size}")
                            for (addr in addresses) {
                                Log.d(TAG, "地址: ${addr.fullAddress}, 收件人: ${addr.recipient}")
                            }
                            addressAdapter?.notifyDataSetChanged()
                            updateEmptyState()
                        }
                    } else {
                        val errorMsg = response.body()?.message ?: "加载失败"
                        UnifiedToast.showError(this@AddressListActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                    progressBar.visibility = View.GONE
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showError(this@AddressListActivity, "加载失败: ${e.message}", ColorTheme.DARK_TRANSPARENT)
                    progressBar.visibility = View.GONE
                    updateEmptyState()
                }
            }
        }
    }

    /**
     * 获取当前用户ID
     */
    private fun getCurrentUserId(): Long {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) {
                JwtUtils.getUserIdFromToken(token) ?: 0L
            } else {
                0L
            }
        } catch (e: Exception) {
            0L
        }
    }

    /**
     * 更新空状态显示
     */
    private fun updateEmptyState() {
        if (addresses.isEmpty()) {
            recyclerView.visibility = View.GONE
            emptyView.visibility = View.VISIBLE
        } else {
            recyclerView.visibility = View.VISIBLE
            emptyView.visibility = View.GONE
        }
    }

    /**
     * 点击地址项
     */
    private fun onAddressClicked(address: AddressResponse) {
        // 如果有外部传入的选择模式，则返回选中的地址
        val resultIntent = Intent().apply {
            putExtra(RESULT_ADDRESS_ID, address.id)
            putExtra(RESULT_ADDRESS, address.fullAddress)
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    /**
     * 设置默认地址
     */
    private fun setDefaultAddress(address: AddressResponse) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val api = ApiClient.createService(UserApiService::class.java)
                val response = api.setDefaultAddress(address.id)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body()?.code == 200) {
                        UnifiedToast.showSuccess(this@AddressListActivity, "设置成功", ColorTheme.DARK_TRANSPARENT)
                        loadAddresses()
                    } else {
                        val errorMsg = response.body()?.message ?: "设置失败"
                        UnifiedToast.showError(this@AddressListActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showError(this@AddressListActivity, "设置失败: ${e.message}", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 确认删除地址
     */
    private fun confirmDeleteAddress(address: AddressResponse) {
        AlertDialog.Builder(this)
            .setTitle("删除地址后无法恢复")
            .setMessage("确定要删除该收货地址吗？")
            .setPositiveButton("删除") { _, _ ->
                deleteAddress(address)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /**
     * 删除地址
     */
    private fun deleteAddress(address: AddressResponse) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val api = ApiClient.createService(UserApiService::class.java)
                val response = api.deleteAddress(address.id)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body()?.code == 200) {
                        UnifiedToast.showSuccess(this@AddressListActivity, "删除成功", ColorTheme.DARK_TRANSPARENT)
                        loadAddresses()
                    } else {
                        val errorMsg = response.body()?.message ?: "删除失败"
                        UnifiedToast.showError(this@AddressListActivity, errorMsg, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    UnifiedToast.showError(this@AddressListActivity, "删除失败: ${e.message}", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 收货地址适配器
     */
    inner class AddressAdapter(
        private val items: List<AddressResponse>,
        private val onItemClick: (AddressResponse) -> Unit
    ) : RecyclerView.Adapter<AddressAdapter.ViewHolder>() {

        private var setDefaultListener: ((AddressResponse) -> Unit)? = null
        private var deleteListener: ((AddressResponse) -> Unit)? = null

        fun setOnSetDefaultListener(listener: (AddressResponse) -> Unit) {
            setDefaultListener = listener
        }

        fun setOnDeleteListener(listener: (AddressResponse) -> Unit) {
            deleteListener = listener
        }

        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ViewHolder {
            val view = layoutInflater.inflate(R.layout.item_address, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val address = items[position]
            holder.bind(address)
        }

        override fun getItemCount(): Int = items.size

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val addressRegion: TextView = itemView.findViewById(R.id.addressRegion)
            private val addressDetail: TextView = itemView.findViewById(R.id.addressDetail)
            private val addressNamePhone: TextView = itemView.findViewById(R.id.addressNamePhone)
            private val actionSetDefaultText: TextView = itemView.findViewById(R.id.actionSetDefaultText)
            private val actionDelete: TextView = itemView.findViewById(R.id.actionDelete)
            private val actionCopy: TextView = itemView.findViewById(R.id.actionCopy)
            private val actionEdit: TextView = itemView.findViewById(R.id.actionEdit)

            fun bind(address: AddressResponse) {
                // 显示地区信息
                val region = buildString {
                    address.province?.let { append(it) }
                    address.city?.let { append(it) }
                    address.district?.let { append(it) }
                }
                addressRegion.text = region.ifEmpty { "未设置地区" }
                // 使用单独的详细地址字段，避免与省市区重复
                addressDetail.text = address.address ?: address.fullAddress
                addressNamePhone.text = "${address.recipient} ${address.phone}"

                // 设置选中/未选中状态的背景
                if (address.isDefault) {
                    itemView.setBackgroundResource(R.drawable.bg_address_item_selected)
                    actionSetDefaultText.text = "默认地址"
                    actionSetDefaultText.setTextColor(android.graphics.Color.parseColor("#999999"))
                } else {
                    itemView.setBackgroundResource(R.drawable.bg_address_item_unselected)
                    actionSetDefaultText.text = "设为默认"
                    actionSetDefaultText.setTextColor(android.graphics.Color.parseColor("#FF4C6B"))
                }

                // 如果是默认地址，隐藏"设为默认"按钮
                actionSetDefaultText.visibility = if (address.isDefault) View.GONE else View.VISIBLE

                // 点击事件
                itemView.setOnClickListener { onItemClick(address) }

                // 设置默认
                actionSetDefaultText.setOnClickListener { setDefaultListener?.invoke(address) }

                // 删除
                actionDelete.setOnClickListener { deleteListener?.invoke(address) }

                // 复制
                actionCopy.setOnClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val clip = android.content.ClipData.newPlainText("地址", address.fullAddress)
                    clipboard.setPrimaryClip(clip)
                    UnifiedToast.showCenter(itemView.context, "已复制到剪贴板", ColorTheme.DARK_TRANSPARENT)
                }

                // 修改
                actionEdit.setOnClickListener {
                    if (address.id <= 0) {
                        UnifiedToast.showCenter(itemView.context, "地址信息无效，无法修改", ColorTheme.DARK_TRANSPARENT)
                        return@setOnClickListener
                    }
                    // 跳转到地址编辑页面
                    val intent = Intent(itemView.context, AddAddressActivity::class.java).apply {
                        putExtra(AddAddressActivity.EXTRA_IS_EDIT, true)
                        putExtra(AddAddressActivity.EXTRA_ADDRESS_ID, address.id)
                    }
                    startActivity(intent)
                }
            }
        }
    }
}
