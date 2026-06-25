package com.tiktok.android_app

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.ProductDetailResponse
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class CartActivity : AppCompatActivity() {

    private lateinit var backBtn: ImageView
    private lateinit var titleTv: TextView
    private lateinit var countTv: TextView
    private lateinit var clearCartBtn: TextView
    private lateinit var recycler: RecyclerView
    private lateinit var totalPriceTv: TextView
    private lateinit var checkoutBtn: View
    private lateinit var checkoutBtnText: TextView
    private lateinit var invertSelectBtn: android.view.View
    // optional reference to checkbox image inside invertSelectBtn
    private lateinit var invertSelectCheckbox: android.widget.ImageView
    private lateinit var adapter: CartAdapter
    private lateinit var emptyView: TextView
    private val api by lazy { ApiClient.createService(MallApi::class.java) }

    companion object {
        private const val REQUEST_CHECKOUT = 1001  // 请求码：结算页面
    }

    // 广播接收器：监听购物车刷新事件
    private val cartRefreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == OrderDetailActivity.ACTION_CART_REFRESH) {
                val reason = intent.getStringExtra(OrderDetailActivity.EXTRA_REFRESH_REASON)
                Log.d("CartActivity", "收到购物车刷新广播: reason=$reason")
                // 重新加载购物车数据
                loadCartItems()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cart)

        // 检查登录状态
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = token?.let {
            try {
                com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(it)
            } catch (e: Exception) {
                0L
            }
        } ?: 0L

        if (userId <= 0) {
            // 未登录，提示用户
            UnifiedToast.showCenter(this, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
            finish()
            return
        }

        // set status bar icons to dark (black) for light background
        try {
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}

        backBtn = findViewById(R.id.cartBackBtn)
        titleTv = findViewById(R.id.cartTitle)
        countTv = findViewById(R.id.cartCountText)
        clearCartBtn = findViewById(R.id.clearCartBtn)
        recycler = findViewById(R.id.cartRecycler)
        totalPriceTv = findViewById(R.id.cartTotalPrice)
        checkoutBtn = findViewById(R.id.checkoutBtn)
        checkoutBtnText = findViewById(R.id.checkoutBtnText)
        invertSelectBtn = findViewById(R.id.invertSelectBtn)
        invertSelectCheckbox = findViewById(R.id.invertSelectCheckbox)
        emptyView = findViewById(R.id.cartEmpty)

        backBtn.setOnClickListener { finish() }

        recycler.layoutManager = LinearLayoutManager(this)
        adapter = CartAdapter(mutableListOf(), { item ->
            // when quantity changed, update total and sync to backend when focus lost (or immediately)
            updateTotals()
            // sync to backend
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val userIdStr = prefs.getString("user_id", "") ?: ""
            val userId = userIdStr.toLongOrNull() ?: return@CartAdapter
            // skuId 可以为 null（无规格商品）
            val req = com.tiktok.android_app.network.UpdateCartItemRequest(skuId = item.skuId, productId = item.productId, quantity = item.quantity)
            api.updateCartItem(userId, req).enqueue(object : Callback<Any> {
                override fun onResponse(call: Call<Any>, response: Response<Any>) {
                    // no-op; optionally show toast on failure
                }
                override fun onFailure(call: Call<Any>, t: Throwable) {
                    // optionally notify user
                }
            })
        }, { _ ->
            // selection changed -> update totals
            updateTotals()
        }, { item ->
            // onRemove: confirm deletion already handled in adapter; here perform backend delete (via update quantity=0) and update UI
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val userIdStr = prefs.getString("user_id", "") ?: ""
            val userId = userIdStr.toLongOrNull() ?: return@CartAdapter
            // skuId 可以为 null（无规格商品）
            val req = com.tiktok.android_app.network.UpdateCartItemRequest(skuId = item.skuId, productId = item.productId, quantity = 0)
            api.updateCartItem(userId, req).enqueue(object : Callback<Any> {
                override fun onResponse(call: Call<Any>, response: Response<Any>) {
                    runOnUiThread {
                        val newList = adapter.items.filterNot { it.id == item.id }
                        adapter.updateItems(newList)
                        updateTotals()
                    }
                }
                override fun onFailure(call: Call<Any>, t: Throwable) {
                    // optionally notify user
                }
            })
        })
        recycler.adapter = adapter

        // collapse expanded qty when user scrolls or taps outside items
        recycler.setOnTouchListener { _, _ ->
            try { adapter.collapseExpanded() } catch (_: Exception) {}
            false
        }
        recycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                    try { adapter.collapseExpanded() } catch (_: Exception) {}
                }
            }
        })

        // also collapse when tapping anywhere outside (decorView)
        val decor = window.decorView
        decor.setOnTouchListener { _, _ ->
            try { adapter.collapseExpanded() } catch (_: Exception) {}
            false
        }

        checkoutBtn.setOnClickListener {
            // collect selected items and launch CheckoutActivity
            try {
                val selected = adapter.items.filter { it.selected }
                if (selected.isEmpty()) {
                    UnifiedToast.showCenter(this, "请选择要结算的商品", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }
                val arr = JSONArray()
                for (it in selected) {
                    val obj = JSONObject()
                    obj.put("id", it.id)
                    obj.put("skuId", it.skuId ?: JSONObject.NULL)  // 正确处理 null 值
                    obj.put("productId", it.productId ?: JSONObject.NULL)  // 正确处理 null 值
                    obj.put("quantity", it.quantity)
                    obj.put("price", it.price)
                    obj.put("productName", it.productName)
                    obj.put("storeName", it.storeName)
                    obj.put("imageUrl", it.imageUrl ?: "")
                    obj.put("spec", it.spec)
                    
                    // 调试日志
                    android.util.Log.d("CartActivity", "结算商品: id=${it.id}, skuId=${it.skuId}, productId=${it.productId}, productName=${it.productName}")
                    
                    arr.put(obj)
                }
                val intent = Intent(this, CheckoutActivity::class.java)
                intent.putExtra("checkout_items", arr.toString())
                startActivityForResult(intent, REQUEST_CHECKOUT)
            } catch (e: Exception) {
                UnifiedToast.showError(this, "无法跳转到结算页：${e.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
            }
        }

        invertSelectBtn.setOnClickListener {
            try {
                // invert selection for all items
                for (i in adapter.items.indices) {
                    val it = adapter.items[i]
                    it.selected = !it.selected
                }
                try { adapter.notifyDataSetChanged() } catch (_: Exception) {}
                updateTotals()
            } catch (_: Exception) {}
        }

        clearCartBtn.setOnClickListener {
            val items = adapter.items
            if (items.isEmpty()) {
                UnifiedToast.showCenter(this, "购物车已经是空的", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            showClearCartConfirmDialog()
        }

        // 注册广播接收器：监听购物车刷新事件
        registerCartRefreshReceiver()

        // load mock or real cart data
        loadCartItems()
    }

    /**
     * 注册购物车刷新广播接收器
     */
    private fun registerCartRefreshReceiver() {
        try {
            val filter = IntentFilter(OrderDetailActivity.ACTION_CART_REFRESH)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(cartRefreshReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(cartRefreshReceiver, filter)
            }
            Log.d("CartActivity", "已注册购物车刷新广播接收器")
        } catch (e: Exception) {
            Log.e("CartActivity", "注册广播接收器失败", e)
        }
    }

    /**
     * 取消注册广播接收器
     */
    private fun unregisterCartRefreshReceiver() {
        try {
            unregisterReceiver(cartRefreshReceiver)
            Log.d("CartActivity", "已取消注册购物车刷新广播接收器")
        } catch (e: Exception) {
            Log.e("CartActivity", "取消注册广播接收器失败", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterCartRefreshReceiver()
    }

    override fun onResume() {
        super.onResume()
        // 刷新购物车数据（从服务器重新加载）
        loadCartItems()
        try {
            // ensure default: all selected when entering cart
            if (adapter.items.isNotEmpty()) {
                for (it in adapter.items) it.selected = true
                try { adapter.notifyDataSetChanged() } catch (_: Exception) {}
                updateTotals()
            }
        } catch (_: Exception) {}
    }

    private fun loadCartItems() {
        // Try to load actual cart via API
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val userIdStr = prefs.getString("user_id", "") ?: ""
        val userId = userIdStr.toLongOrNull()
        if (userId == null || userId == 0L) {
            // no user - show empty state
            adapter.updateItems(emptyList())
            updateTotals()
            return
        }

        api.getCart(userId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                try {
                    val body = response.body()
                    val itemsAny = body?.get("items") as? List<*>
                    if (itemsAny.isNullOrEmpty()) {
                        adapter.updateItems(emptyList())
                        updateTotals()
                        return
                    }
                    val cartItems = mutableListOf<CartItem>()
                    for (it in itemsAny) {
                        try {
                            val m = it as? Map<*, *> ?: continue
                            
                            // 打印原始数据用于调试
                            android.util.Log.d("CartActivity", "处理购物车项原始数据: $m")
                            
                            val id = (m["id"] as? Number)?.toLong() ?: (m["cartItemId"] as? Number)?.toLong() ?: 0L
                            
                            // 正确处理 skuId：null 应该保持为 null，不能转换为 0
                            val skuIdValue = m["skuId"]
                            val skuId: Long? = when (skuIdValue) {
                                is Number -> skuIdValue.toLong()
                                is String -> skuIdValue.toLongOrNull()
                                else -> null
                            }
                            
                            // 正确处理 productId
                            val productIdValue = m["productId"]
                            val productId: Long? = when (productIdValue) {
                                is Number -> productIdValue.toLong()
                                is String -> productIdValue.toLongOrNull()
                                else -> null
                            }
                            
                            // 调试日志
                            android.util.Log.d("CartActivity", "解析购物车项: id=$id, skuId=$skuId (原始=$skuIdValue, type=${skuIdValue?.javaClass?.simpleName}), productId=$productId (原始=$productIdValue, type=${productIdValue?.javaClass?.simpleName})")
                            
                            val quantity = (m["quantity"] as? Number)?.toInt() ?: 1
                            val priceStr = (m["priceAtAdded"] ?: m["price"] ?: "0")?.toString() ?: "0"
                            val displayPrice = if (priceStr.startsWith("¥")) priceStr else "¥$priceStr"
                            // try to use product info returned by API (backend may include productTitle/imageUrl/skuAttrs)
                            val productTitleStr = (m["productTitle"] ?: m["product_name"] ?: m["title"])?.toString()
                            val imageUrlStr = (m["imageUrl"] ?: m["image_url"] ?: m["cover"])?.toString()
                            val skuAttrsStr = (m["skuAttrs"] ?: m["sku_attrs"] ?: m["spec"])?.toString() ?: if (skuId != null && skuId > 0) "默认规格" else "默认规格"
                            // use backend-provided standard field `storeName` (frontend no longer attempts multiple fallbacks)
                            val storeNameStr = (m["storeName"])?.toString() ?: "店铺"
                            val storeLogoUrlStr = (m["storeLogoUrl"] ?: m["store_logo"] ?: m["shopLogo"] ?: m["storeLogo"] ?: "")?.toString()
                            val storeIdNum = (m["storeId"] as? Number)?.toLong()
                            // skuId 和 productId 可以为 null（无规格商品）
                            val ci = CartItem(id, skuId, productId, storeIdNum, storeNameStr, storeLogoUrlStr, imageUrlStr ?: "", productTitleStr ?: "商品加载中", skuAttrsStr, displayPrice, quantity, selected = true)
                            cartItems.add(ci)
                            // if backend didn't provide productTitle/imageUrl, fetch details when productId available
                            if (productTitleStr.isNullOrEmpty() && productId != null && productId > 0) {
                                api.getProduct(productId).enqueue(object : retrofit2.Callback<ProductDetailResponse> {
                                    override fun onResponse(call: retrofit2.Call<ProductDetailResponse>, response: retrofit2.Response<ProductDetailResponse>) {
                                        val p = response.body()
                                        if (p != null) {
                                            // find created cart item and update
                                            runOnUiThread {
                                                val idx = cartItems.indexOf(ci)
                                                if (idx >= 0) {
                                                    val imageUrl = p.images?.firstOrNull()?.values?.firstOrNull()?.toString() ?: p.images?.firstOrNull().toString()
                                                    cartItems[idx] = ci.copy(storeName = p.storeName ?: "店铺", storeLogoUrl = p.storeLogoUrl ?: ci.storeLogoUrl, imageUrl = imageUrl, productName = p.title ?: "商品", spec = p.skus?.firstOrNull()?.skuCode ?: skuAttrsStr, price = displayPrice, quantity = quantity, productId = productId)
                                                    adapter.updateItems(cartItems)
                                                    updateTotals()
                                                }
                                            }
                                        }
                                    }
                                    override fun onFailure(call: retrofit2.Call<ProductDetailResponse>, t: Throwable) {}
                                })
                            } else {
                                // backend provided title/image/skuAttrs — use skuAttrs as spec (or default)
                                val specToShow = skuAttrsStr
                                val idx = cartItems.indexOf(ci)
                                if (idx >= 0) {
                                    cartItems[idx] = ci.copy(productName = productTitleStr ?: ci.productName, imageUrl = imageUrlStr ?: ci.imageUrl, spec = specToShow, price = displayPrice, quantity = quantity)
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    adapter.updateItems(cartItems)
                    updateTotals()
                } catch (e: Exception) {
                    adapter.updateItems(emptyList())
                    updateTotals()
                }
            }
            override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                // fallback to empty
                adapter.updateItems(emptyList())
                updateTotals()
            }
        })
    }

    private fun updateTotals() {
        val items = adapter.items
        var total = 0.0
        var selectedQuantity = 0
        var selectedItemCount = 0
        for (it in items) {
            if (it.selected) {
                val num = it.price.replace("¥", "").replace(",", "").trim()
                val v = num.toDoubleOrNull() ?: 0.0
                total += v * it.quantity
                selectedQuantity += it.quantity
                selectedItemCount += 1
            }
        }
        // Show number of distinct items in cart (count each cart item once), include unselected items
        val itemCountDisplay = items.size
        countTv.text = "($itemCountDisplay)"
        // format to remove .0 when integer
        val totalText = if (total % 1.0 == 0.0) "¥${total.toLong()}" else "¥${"%.2f".format(total)}"
        totalPriceTv.text = totalText
        // update checkout button with selected item count (count each selected cart item as 1)
        try {
            val selectedCount = selectedItemCount
            if (::checkoutBtnText.isInitialized) checkoutBtnText.text = "结算(${selectedCount})"
        } catch (_: Exception) {}
        // refresh invert-select checkbox visual
        try { if (::invertSelectCheckbox.isInitialized) {
            val allSelected = adapter.items.isNotEmpty() && adapter.items.all { it.selected }
            invertSelectCheckbox.setImageResource(
                if (allSelected) com.tiktok.android_app.R.drawable.checkbox_circle_checked
                else com.tiktok.android_app.R.drawable.checkbox_circle_unchecked
            )
        } } catch (_: Exception) {}
        // show empty view when no items
        if (adapter.itemCount == 0) {
            emptyView.visibility = View.VISIBLE
            recycler.visibility = View.GONE
        } else {
            emptyView.visibility = View.GONE
            recycler.visibility = View.VISIBLE
        }
    }

    private fun clearAllCartItems(items: List<CartItem>) {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val userIdStr = prefs.getString("user_id", "") ?: ""
        val userId = userIdStr.toLongOrNull() ?: return

        var completed = 0
        val total = items.size
        for (item in items) {
            val req = com.tiktok.android_app.network.UpdateCartItemRequest(
                skuId = item.skuId,
                productId = item.productId,
                quantity = 0
            )
            api.updateCartItem(userId, req).enqueue(object : Callback<Any> {
                override fun onResponse(call: Call<Any>, response: Response<Any>) {
                    completed++
                    if (completed == total) {
                        runOnUiThread {
                            UnifiedToast.showCenter(
                                this@CartActivity,
                                "购物车已清空",
                                com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT
                            )
                            adapter.updateItems(emptyList())
                            updateTotals()
                        }
                    }
                }
                override fun onFailure(call: Call<Any>, t: Throwable) {
                    completed++
                    if (completed == total) {
                        runOnUiThread {
                            adapter.updateItems(emptyList())
                            updateTotals()
                        }
                    }
                }
            })
        }
    }

    private fun showClearCartConfirmDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_clear_cart, null)
        val dialog = android.app.AlertDialog.Builder(this).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.setView(dialogView)

        dialogView.findViewById<android.widget.TextView>(R.id.dialogCancelBtn).setOnClickListener {
            dialog.dismiss()
        }
        dialogView.findViewById<android.widget.TextView>(R.id.dialogConfirmBtn).setOnClickListener {
            dialog.dismiss()
            clearAllCartItems(adapter.items.toList())
        }
        dialog.show()
    }

    /**
     * 处理从结算页面返回的结果
     * 订单创建成功后，刷新购物车数据
     */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CHECKOUT && resultCode == Activity.RESULT_OK) {
            // 从结算页面返回且订单已创建/支付，重新加载购物车数据
            loadCartItems()
        }
    }
}

