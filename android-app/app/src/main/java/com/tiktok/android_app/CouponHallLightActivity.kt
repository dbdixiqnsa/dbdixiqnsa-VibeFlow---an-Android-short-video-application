package com.tiktok.android_app

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.CouponHallLightAdapter
import com.tiktok.android_app.model.Coupon
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.network.CouponApi
import com.tiktok.android_app.network.ClaimCouponRequest
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.utils.UnifiedToast
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * 优惠券大厅页面（浅色主题）
 */
class CouponHallLightActivity : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var recyclerCouponHall: RecyclerView
    private lateinit var loadingContainer: LinearLayout
    private lateinit var emptyContainer: LinearLayout

    // 类型筛选
    private lateinit var tabAll: TextView
    private lateinit var tabFullReduce: TextView
    private lateinit var tabDiscount: TextView

    // 时效筛选
    private lateinit var tabTimeAll: TextView
    private lateinit var tabTimeLimited: TextView
    private lateinit var tabTimePermanent: TextView

    private lateinit var couponAdapter: CouponHallLightAdapter
    private var allCoupons: List<Coupon> = emptyList()

    // 当前筛选状态
    private var currentType = "ALL"        // ALL / FULL_REDUCE / DISCOUNT
    private var currentTimeFilter = "ALL"   // ALL / LIMITED / PERMANENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.coupon_hall_bg)
        setContentView(R.layout.activity_coupon_hall_light)

        initViews()
        setupRecyclerView()
        setupTypeTabs()
        setupTimeTabs()
        // 初始化默认选中样式（通过代码而非 XML 确保一致性）
        updateTypeTabs()
        updateTimeTabs()
        loadCoupons()
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        recyclerCouponHall = findViewById(R.id.recyclerCouponHall)
        loadingContainer = findViewById(R.id.loadingContainer)
        emptyContainer = findViewById(R.id.emptyContainer)

        tabAll = findViewById(R.id.tabAll)
        tabFullReduce = findViewById(R.id.tabFullReduce)
        tabDiscount = findViewById(R.id.tabDiscount)

        tabTimeAll = findViewById(R.id.tabTimeAll)
        tabTimeLimited = findViewById(R.id.tabTimeLimited)
        tabTimePermanent = findViewById(R.id.tabTimePermanent)

        btnBack.setOnClickListener {
            finish()
        }
    }

    private fun setupRecyclerView() {
        couponAdapter = CouponHallLightAdapter { coupon ->
            claimCoupon(coupon)
        }
        recyclerCouponHall.layoutManager = LinearLayoutManager(this)
        recyclerCouponHall.adapter = couponAdapter
    }

    private fun setupTypeTabs() {
        tabAll.setOnClickListener {
            currentType = "ALL"
            updateTypeTabs()
            filterCoupons()
        }

        tabFullReduce.setOnClickListener {
            currentType = "FULL_REDUCE"
            updateTypeTabs()
            filterCoupons()
        }

        tabDiscount.setOnClickListener {
            currentType = "DISCOUNT"
            updateTypeTabs()
            filterCoupons()
        }
    }

    private fun setupTimeTabs() {
        tabTimeAll.setOnClickListener {
            currentTimeFilter = "ALL"
            updateTimeTabs()
            filterCoupons()
        }

        tabTimeLimited.setOnClickListener {
            currentTimeFilter = "LIMITED"
            updateTimeTabs()
            filterCoupons()
        }

        tabTimePermanent.setOnClickListener {
            currentTimeFilter = "PERMANENT"
            updateTimeTabs()
            filterCoupons()
        }
    }

    private fun updateTypeTabs() {
        val selectedBg = getDrawable(R.drawable.bg_coupon_hall_light_filter_selected)
        val unselectedBg = getDrawable(R.drawable.bg_coupon_hall_light_filter_unselected)

        // 先全部重置为未选中
        tabAll.setBackground(unselectedBg)
        tabAll.setTextColor(getColor(R.color.black))
        tabFullReduce.setBackground(unselectedBg)
        tabFullReduce.setTextColor(getColor(R.color.black))
        tabDiscount.setBackground(unselectedBg)
        tabDiscount.setTextColor(getColor(R.color.black))

        // 只把当前选中的那个设为选中样式
        when (currentType) {
            "ALL" -> {
                tabAll.setBackground(selectedBg)
                tabAll.setTextColor(getColor(R.color.white))
            }
            "FULL_REDUCE" -> {
                tabFullReduce.setBackground(selectedBg)
                tabFullReduce.setTextColor(getColor(R.color.white))
            }
            "DISCOUNT" -> {
                tabDiscount.setBackground(selectedBg)
                tabDiscount.setTextColor(getColor(R.color.white))
            }
        }
    }

    private fun updateTimeTabs() {
        val selectedBg = getDrawable(R.drawable.bg_coupon_hall_light_filter_selected)
        val unselectedBg = getDrawable(R.drawable.bg_coupon_hall_light_filter_unselected)

        // 先全部重置为未选中
        tabTimeAll.setBackground(unselectedBg)
        tabTimeAll.setTextColor(getColor(R.color.black))
        tabTimeLimited.setBackground(unselectedBg)
        tabTimeLimited.setTextColor(getColor(R.color.black))
        tabTimePermanent.setBackground(unselectedBg)
        tabTimePermanent.setTextColor(getColor(R.color.black))

        // 只把当前选中的那个设为选中样式
        when (currentTimeFilter) {
            "ALL" -> {
                tabTimeAll.setBackground(selectedBg)
                tabTimeAll.setTextColor(getColor(R.color.white))
            }
            "LIMITED" -> {
                tabTimeLimited.setBackground(selectedBg)
                tabTimeLimited.setTextColor(getColor(R.color.white))
            }
            "PERMANENT" -> {
                tabTimePermanent.setBackground(selectedBg)
                tabTimePermanent.setTextColor(getColor(R.color.white))
            }
        }
    }

    private fun getUserId(): Long {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        return token?.let {
            try {
                JwtUtils.getUserIdFromToken(it) ?: 0L
            } catch (e: Exception) {
                0L
            }
        } ?: 0L
    }

    private fun loadCoupons() {
        loadingContainer.visibility = View.VISIBLE
        emptyContainer.visibility = View.GONE

        val userId = getUserId()
        if (userId <= 0) {
            Toast.makeText(this, "请先登录", Toast.LENGTH_SHORT).show()
            loadingContainer.visibility = View.GONE
            return
        }

        val api = ApiClient.getCouponApi()
        api.getClaimableCoupons().enqueue(object : Callback<ApiResponse<List<Coupon>>> {
            override fun onResponse(
                call: Call<ApiResponse<List<Coupon>>>,
                response: Response<ApiResponse<List<Coupon>>>
            ) {
                loadingContainer.visibility = View.GONE

                if (response.isSuccessful && response.body()?.code == 200) {
                    val data = response.body()?.data
                    if (!data.isNullOrEmpty()) {
                        allCoupons = data
                        filterCoupons()
                    } else {
                        showEmptyState()
                    }
                } else {
                    showEmptyState()
                }
            }

            override fun onFailure(call: Call<ApiResponse<List<Coupon>>>, t: Throwable) {
                loadingContainer.visibility = View.GONE
                UnifiedToast.showCenter(this@CouponHallLightActivity, "加载失败：" + t.message, ColorTheme.DARK_TRANSPARENT)
                showEmptyState()
            }
        })
    }

    private fun filterCoupons() {
        var filtered = allCoupons

        when (currentType) {
            "FULL_REDUCE" -> filtered = filtered.filter { it.type == "FULL_REDUCE" }
            "DISCOUNT" -> filtered = filtered.filter { it.type == "DISCOUNT" }
        }

        when (currentTimeFilter) {
            "LIMITED" -> filtered = filtered.filter { !it.isPermanent }
            "PERMANENT" -> filtered = filtered.filter { it.isPermanent }
        }

        if (filtered.isEmpty()) {
            showEmptyState()
        } else {
            emptyContainer.visibility = View.GONE
            recyclerCouponHall.visibility = View.VISIBLE
            couponAdapter.updateData(filtered)
        }
    }

    private fun showEmptyState() {
        emptyContainer.visibility = View.VISIBLE
        recyclerCouponHall.visibility = View.GONE
    }

    private fun claimCoupon(coupon: Coupon) {
        val userId = getUserId()
        if (userId <= 0) {
            Toast.makeText(this, "请先登录", Toast.LENGTH_SHORT).show()
            return
        }

        val request = ClaimCouponRequest(coupon.id)
        val api = ApiClient.getCouponApi()
        api.claimCoupon(request).enqueue(object : Callback<ApiResponse<String>> {
            override fun onResponse(
                call: Call<ApiResponse<String>>,
                response: Response<ApiResponse<String>>
            ) {
                if (response.isSuccessful && response.body()?.code == 200) {
                    UnifiedToast.showCenter(this@CouponHallLightActivity, "领取成功", ColorTheme.DARK_TRANSPARENT)
                    updateCouponClaimStatus(coupon.id)
                } else {
                    val message = response.body()?.message ?: "领取失败"
                    UnifiedToast.showCenter(this@CouponHallLightActivity, message, ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<ApiResponse<String>>, t: Throwable) {
                UnifiedToast.showCenter(this@CouponHallLightActivity, "领取失败：" + t.message, ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    private fun updateCouponClaimStatus(couponId: Long) {
        allCoupons = allCoupons.filter { c -> c.id != couponId }
        filterCoupons()
    }
}
