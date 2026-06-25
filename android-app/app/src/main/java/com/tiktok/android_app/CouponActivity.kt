package com.tiktok.android_app

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.CouponAdapter
import com.tiktok.android_app.model.UserCoupon
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.network.CouponApi
import com.tiktok.android_app.utils.UnifiedToast
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * 优惠券列表页面
 */
class CouponActivity : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var statusBarPlaceholder: View
    private lateinit var tabTypeAll: TextView
    private lateinit var tabTypeFullReduce: TextView
    private lateinit var tabTypeDiscount: TextView
    private lateinit var tabStatusAll: TextView
    private lateinit var tabStatusUnused: TextView
    private lateinit var tabStatusUsed: TextView
    private lateinit var tabStatusFrozen: TextView
    private lateinit var tabStatusExpired: TextView
    private lateinit var recyclerCoupons: RecyclerView
    private lateinit var emptyState: LinearLayout
    private lateinit var loadingView: FrameLayout

    private lateinit var couponAdapter: CouponAdapter
    private var currentType = "ALL"      // 优惠券类型筛选
    private var currentStatus = "ALL"    // 使用状态筛选

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_coupon)

        setupStatusBar()
        initViews()
        setupRecyclerView()
        setupTypeTabs()
        setupStatusTabs()
        loadCoupons()
    }

    private fun setupStatusBar() {
        // 设置状态栏图标为深色
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        statusBarPlaceholder = findViewById(R.id.statusBarPlaceholder)

        // 动态设置状态栏占位高度
        this@CouponActivity.window.decorView.post {
            val statusBarHeight = getStatusBarHeight()
            statusBarPlaceholder.layoutParams.height = statusBarHeight
            statusBarPlaceholder.requestLayout()
        }

        // 类型筛选
        tabTypeAll = findViewById(R.id.tabTypeAll)
        tabTypeFullReduce = findViewById(R.id.tabTypeFullReduce)
        tabTypeDiscount = findViewById(R.id.tabTypeDiscount)

        // 状态筛选
        tabStatusAll = findViewById(R.id.tabStatusAll)
        tabStatusUnused = findViewById(R.id.tabStatusUnused)
        tabStatusUsed = findViewById(R.id.tabStatusUsed)
        tabStatusFrozen = findViewById(R.id.tabStatusFrozen)
        tabStatusExpired = findViewById(R.id.tabStatusExpired)

        recyclerCoupons = findViewById(R.id.recyclerCoupons)
        emptyState = findViewById(R.id.emptyState)
        loadingView = findViewById(R.id.loadingView)

        btnBack.setOnClickListener { finish() }
    }

    private fun setupRecyclerView() {
        couponAdapter = CouponAdapter { coupon ->
            // 优惠券点击事件
        }
        recyclerCoupons.layoutManager = LinearLayoutManager(this)
        recyclerCoupons.adapter = couponAdapter
    }

    // 设置类型筛选标签
    private fun setupTypeTabs() {
        tabTypeAll.setOnClickListener { switchType("ALL") }
        tabTypeFullReduce.setOnClickListener { switchType("FULL_REDUCE") }
        tabTypeDiscount.setOnClickListener { switchType("DISCOUNT") }
    }

    // 设置状态筛选标签
    private fun setupStatusTabs() {
        tabStatusAll.setOnClickListener { switchStatus("ALL") }
        tabStatusUnused.setOnClickListener { switchStatus("UNUSED") }
        tabStatusUsed.setOnClickListener { switchStatus("USED") }
        tabStatusFrozen.setOnClickListener { switchStatus("FROZEN") }
        tabStatusExpired.setOnClickListener { switchStatus("EXPIRED") }
    }

    private fun switchType(type: String) {
        currentType = type
        updateTypeStyles()
        loadCoupons()
    }

    private fun switchStatus(status: String) {
        currentStatus = status
        updateStatusStyles()
        loadCoupons()
    }

    private fun updateTypeStyles() {
        val selectedTabs = listOf(tabTypeAll, tabTypeFullReduce, tabTypeDiscount)
        val tabMap = mapOf(
            tabTypeAll to "ALL",
            tabTypeFullReduce to "FULL_REDUCE",
            tabTypeDiscount to "DISCOUNT"
        )

        selectedTabs.forEach { tab ->
            val isSelected = tabMap[tab] == currentType
            if (isSelected) {
                tab.setBackgroundResource(R.drawable.bg_filter_selected)
                tab.setTextColor(getColor(R.color.white))
            } else {
                tab.setBackgroundResource(R.drawable.bg_filter_unselected)
                tab.setTextColor(0xFF666666.toInt())
            }
        }
    }

    private fun updateStatusStyles() {
        val selectedTabs = listOf(tabStatusAll, tabStatusUnused, tabStatusUsed, tabStatusFrozen, tabStatusExpired)
        val tabMap = mapOf(
            tabStatusAll to "ALL",
            tabStatusUnused to "UNUSED",
            tabStatusUsed to "USED",
            tabStatusFrozen to "FROZEN",
            tabStatusExpired to "EXPIRED"
        )

        selectedTabs.forEach { tab ->
            val isSelected = tabMap[tab] == currentStatus
            if (isSelected) {
                tab.setBackgroundResource(R.drawable.bg_filter_selected)
                tab.setTextColor(getColor(R.color.white))
            } else {
                tab.setBackgroundResource(R.drawable.bg_filter_unselected)
                tab.setTextColor(0xFF666666.toInt())
            }
        }
    }

    private fun loadCoupons() {
        showLoading()

        val api = ApiClient.getCouponApi()
        val statusParam = if (currentStatus == "ALL") null else currentStatus

        api.getMyCoupons(statusParam).enqueue(object : Callback<ApiResponse<List<UserCoupon>>> {
            override fun onResponse(call: Call<ApiResponse<List<UserCoupon>>>, response: Response<ApiResponse<List<UserCoupon>>>) {
                hideLoading()
                if (response.isSuccessful) {
                    val apiResponse = response.body()
                    if (apiResponse?.code == 200) {
                        val allCoupons = apiResponse.data ?: emptyList()
                        // 在前端按类型筛选
                        val filteredCoupons = filterByType(allCoupons)
                        updateUI(filteredCoupons)
                    } else {
                        UnifiedToast.showError(this@CouponActivity, apiResponse?.message ?: "加载失败")
                    }
                } else {
                    UnifiedToast.showError(this@CouponActivity, "加载失败: ${response.code()}")
                }
            }

            override fun onFailure(call: Call<ApiResponse<List<UserCoupon>>>, t: Throwable) {
                hideLoading()
                UnifiedToast.showError(this@CouponActivity, "网络错误: ${t.message}")
            }
        })
    }

    // 按类型筛选
    private fun filterByType(coupons: List<UserCoupon>): List<UserCoupon> {
        return if (currentType == "ALL") {
            coupons
        } else {
            coupons.filter { it.couponType == currentType }
        }
    }

    private fun updateUI(coupons: List<UserCoupon>) {
        if (coupons.isEmpty()) {
            recyclerCoupons.visibility = View.GONE
            emptyState.visibility = View.VISIBLE
        } else {
            recyclerCoupons.visibility = View.VISIBLE
            emptyState.visibility = View.GONE
            couponAdapter.updateData(coupons)
        }
    }

    private fun showLoading() {
        loadingView.visibility = View.VISIBLE
        recyclerCoupons.visibility = View.GONE
        emptyState.visibility = View.GONE
    }

    private fun hideLoading() {
        loadingView.visibility = View.GONE
    }

    private fun getStatusBarHeight(): Int {
        val resourceId = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resourceId > 0) {
            resources.getDimensionPixelSize(resourceId)
        } else {
            dpToPx(24)
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
}
