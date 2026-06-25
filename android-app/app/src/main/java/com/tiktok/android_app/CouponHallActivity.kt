package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.CouponHallAdapter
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
 * 优惠券大厅页面
 */
class CouponHallActivity : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var claimAllBtn: TextView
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

    private lateinit var couponAdapter: CouponHallAdapter
    private var allCoupons: List<Coupon> = emptyList()
    private var pendingRemoveCouponId: Long? = null  // 待移除的优惠券ID

    // 领取成功弹窗
    private var claimDialog: View? = null

    // 当前筛选状态
    private var currentType = "ALL"        // ALL / FULL_REDUCE / DISCOUNT
    private var currentTimeFilter = "ALL"   // ALL / LIMITED / PERMANENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 主题默认 windowBackground 为深色，需覆盖否则列表/空状态区域会透出黑色
        window.setBackgroundDrawableResource(R.color.coupon_hall_bg)
        setContentView(R.layout.activity_coupon_hall)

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
        claimAllBtn = findViewById(R.id.claimAllBtn)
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

        claimAllBtn.setOnClickListener {
            claimAllCoupons()
        }
    }

    private fun setupRecyclerView() {
        couponAdapter = CouponHallAdapter { coupon ->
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
        val selectedBg = getDrawable(R.drawable.bg_filter_selected)
        val unselectedBg = getDrawable(R.drawable.bg_filter_unselected)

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
        val selectedBg = getDrawable(R.drawable.bg_filter_selected)
        val unselectedBg = getDrawable(R.drawable.bg_filter_unselected)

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
                UnifiedToast.showCenter(this@CouponHallActivity, "加载失败：" + t.message, ColorTheme.DARK_TRANSPARENT)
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
            updateClaimAllBtnState()
        }
    }

    private fun showEmptyState() {
        emptyContainer.visibility = View.VISIBLE
        recyclerCouponHall.visibility = View.GONE
        claimAllBtn.visibility = View.GONE
    }

    private fun updateClaimAllBtnState() {
        val hasClaimable = couponAdapter.getCurrentData().any { it.canClaim }
        claimAllBtn.visibility = if (hasClaimable) View.VISIBLE else View.GONE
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
                    // 记录待移除的优惠券ID
                    pendingRemoveCouponId = coupon.id
                    // 先刷新优惠券列表
                    refreshCouponListThenShowSuccess(coupon)
                } else {
                    val message = response.body()?.message ?: "领取失败"
                    UnifiedToast.showCenter(this@CouponHallActivity, message, ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<ApiResponse<String>>, t: Throwable) {
                UnifiedToast.showCenter(this@CouponHallActivity, "领取失败：" + t.message, ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    private fun claimAllCoupons() {
        val claimable = couponAdapter.getCurrentData().filter { it.canClaim }
        if (claimable.isEmpty()) {
            UnifiedToast.showCenter(this, "暂无可领取的优惠券", ColorTheme.DARK_TRANSPARENT)
            return
        }

        val userId = getUserId()
        if (userId <= 0) {
            Toast.makeText(this, "请先登录", Toast.LENGTH_SHORT).show()
            return
        }

        var completed = 0
        val total = claimable.size

        for (coupon in claimable) {
            val request = ClaimCouponRequest(coupon.id)
            val api = ApiClient.getCouponApi()
            api.claimCoupon(request).enqueue(object : Callback<ApiResponse<String>> {
                override fun onResponse(
                    call: Call<ApiResponse<String>>,
                    response: Response<ApiResponse<String>>
                ) {
                    completed++
                    if (completed == total) {
                        runOnUiThread {
                            allCoupons = allCoupons.filterNot { c -> claimable.any { it.id == c.id } }
                            filterCoupons()
                            updateClaimAllBtnState()
                            UnifiedToast.showCenter(
                                this@CouponHallActivity,
                                "已领取 ${total} 张优惠券",
                                ColorTheme.DARK_TRANSPARENT
                            )
                        }
                    }
                }

                override fun onFailure(call: Call<ApiResponse<String>>, t: Throwable) {
                    completed++
                    if (completed == total) {
                        runOnUiThread {
                            allCoupons = allCoupons.filterNot { c -> claimable.any { it.id == c.id } }
                            filterCoupons()
                            updateClaimAllBtnState()
                        }
                    }
                }
            })
        }
    }

    /**
     * 刷新优惠券列表后再显示成功弹窗
     */
    private fun refreshCouponListThenShowSuccess(coupon: Coupon) {
        val userId = getUserId()
        if (userId <= 0) return

        val api = ApiClient.getCouponApi()
        api.getClaimableCoupons().enqueue(object : Callback<ApiResponse<List<Coupon>>> {
            override fun onResponse(
                call: Call<ApiResponse<List<Coupon>>>,
                response: Response<ApiResponse<List<Coupon>>>
            ) {
                if (response.isSuccessful && response.body()?.code == 200) {
                    val data = response.body()?.data
                    if (!data.isNullOrEmpty()) {
                        allCoupons = data
                        filterCoupons()
                    } else {
                        showEmptyState()
                    }
                }
                // 列表更新后显示领取成功弹窗
                showClaimSuccessAnimation(coupon)
            }

            override fun onFailure(call: Call<ApiResponse<List<Coupon>>>, t: Throwable) {
                // 即使刷新失败也显示成功弹窗
                showClaimSuccessAnimation(coupon)
            }
        })
    }

    /**
     * 显示领取成功动画
     */
    private fun showClaimSuccessAnimation(coupon: Coupon) {
        val rootView = findViewById<FrameLayout>(android.R.id.content)
        val inflater = LayoutInflater.from(this)

        // 创建弹窗视图
        claimDialog = inflater.inflate(R.layout.dialog_claim_success, rootView, false)
        val dialogContent = claimDialog!!.findViewById<LinearLayout>(R.id.dialogContent)
        val successIcon = claimDialog!!.findViewById<ImageView>(R.id.ivSuccessIcon)
        val tvSuccessTitle = claimDialog!!.findViewById<TextView>(R.id.tvSuccessTitle)
        val btnViewCoupon = claimDialog!!.findViewById<TextView>(R.id.btnViewCoupon)
        val btnLater = claimDialog!!.findViewById<TextView>(R.id.btnLater)

        // 优惠券信息
        val tvDiscountAmount = claimDialog!!.findViewById<TextView>(R.id.tvDiscountAmount)
        val tvCouponName = claimDialog!!.findViewById<TextView>(R.id.tvCouponName)
        val tvThreshold = claimDialog!!.findViewById<TextView>(R.id.tvThreshold)
        val tvValidTime = claimDialog!!.findViewById<TextView>(R.id.tvValidTime)

        // 设置优惠券信息
        if (coupon.isFullReduce()) {
            tvDiscountAmount.text = "¥${coupon.discountValue.toInt()}"
        } else {
            tvDiscountAmount.text = "${coupon.discountValue * 10}折"
        }
        tvCouponName.text = coupon.name
        tvThreshold.text = coupon.getThresholdText()
        tvValidTime.text = if (coupon.isPermanent) {
            "有效期：永久有效"
        } else {
            "有效期至：${formatDate(coupon.endTime ?: "")}"
        }

        rootView.addView(claimDialog)

        // 初始状态：图标和文字都隐藏
        successIcon.alpha = 0f
        tvSuccessTitle.alpha = 0f
        btnViewCoupon.alpha = 0f
        btnLater.alpha = 0f

        // 弹窗整体弹入动画
        val popupInAnim = AnimationUtils.loadAnimation(this, R.anim.claim_popup_in)
        dialogContent.startAnimation(popupInAnim)

        // 图标弹入后，图标放大+旋转爆发特效
        popupInAnim.setAnimationListener(object : android.view.animation.Animation.AnimationListener {
            override fun onAnimationStart(animation: android.view.animation.Animation?) {}
            override fun onAnimationRepeat(animation: android.view.animation.Animation?) {}

            override fun onAnimationEnd(animation: android.view.animation.Animation?) {
                // 直接显示图标（无动画）
                successIcon.alpha = 1f

                // 标题文字淡入
                val titleAnim = AnimationUtils.loadAnimation(this@CouponHallActivity, R.anim.claim_text_appear)
                tvSuccessTitle.startAnimation(titleAnim)
                tvSuccessTitle.alpha = 1f

                // 按钮淡入（延迟100ms）
                btnViewCoupon.postDelayed({
                    val btnAnim = AnimationUtils.loadAnimation(this@CouponHallActivity, R.anim.claim_text_appear)
                    btnViewCoupon.startAnimation(btnAnim)
                    btnViewCoupon.alpha = 1f
                }, 100)

                // 稍后查看按钮淡入（延迟150ms）
                btnLater.postDelayed({
                    val laterAnim = AnimationUtils.loadAnimation(this@CouponHallActivity, R.anim.claim_text_appear)
                    btnLater.startAnimation(laterAnim)
                    btnLater.alpha = 1f
                }, 150)

                // 点击弹窗外关闭弹窗
                claimDialog?.setOnClickListener {
                    dismissClaimDialogWithJump(rootView, false)
                }

                // 查看优惠券按钮点击
                btnViewCoupon.setOnClickListener {
                    dismissClaimDialogWithJump(rootView, true)
                }

                // 稍后查看按钮点击
                btnLater.setOnClickListener {
                    dismissClaimDialog(rootView)
                }
            }
        })
    }

    /**
     * 格式化日期
     */
    private fun formatDate(dateStr: String): String {
        return try {
            if (dateStr.contains("T")) {
                dateStr.substringBefore("T").replace("-", ".")
            } else {
                dateStr.replace("-", ".")
            }
        } catch (e: Exception) {
            dateStr
        }
    }

    /**
     * 关闭领取成功弹窗
     */
    private fun dismissClaimDialog(rootView: FrameLayout) {
        val dialogContent = claimDialog?.findViewById<LinearLayout>(R.id.dialogContent)
        dialogContent?.let {
            val popupOutAnim = AnimationUtils.loadAnimation(this, R.anim.claim_popup_out)
            it.startAnimation(popupOutAnim)

            popupOutAnim.setAnimationListener(object : android.view.animation.Animation.AnimationListener {
                override fun onAnimationStart(animation: android.view.animation.Animation?) {}
                override fun onAnimationRepeat(animation: android.view.animation.Animation?) {}

                override fun onAnimationEnd(animation: android.view.animation.Animation?) {
                    removeDialogAndUpdateList(rootView)
                }
            })
        }
    }

    /**
     * 关闭弹窗并跳转到我的优惠券页面
     */
    private fun dismissClaimDialogWithJump(rootView: FrameLayout, shouldJump: Boolean) {
        val dialogContent = claimDialog?.findViewById<LinearLayout>(R.id.dialogContent)
        dialogContent?.let {
            val popupOutAnim = AnimationUtils.loadAnimation(this, R.anim.claim_popup_out)
            it.startAnimation(popupOutAnim)

            popupOutAnim.setAnimationListener(object : android.view.animation.Animation.AnimationListener {
                override fun onAnimationStart(animation: android.view.animation.Animation?) {}
                override fun onAnimationRepeat(animation: android.view.animation.Animation?) {}

                override fun onAnimationEnd(animation: android.view.animation.Animation?) {
                    removeDialogAndUpdateList(rootView)
                    if (shouldJump) {
                        // 跳转到我的优惠券页面
                        startActivity(Intent(this@CouponHallActivity, CouponActivity::class.java))
                    }
                }
            })
        }
    }

    /**
     * 移除弹窗并更新列表
     */
    private fun removeDialogAndUpdateList(rootView: FrameLayout) {
        // 移除弹窗
        claimDialog?.let { dialog -> rootView.removeView(dialog) }
        claimDialog = null

        // 从列表移除优惠券
        pendingRemoveCouponId?.let { couponId ->
            updateCouponClaimStatus(couponId)
            pendingRemoveCouponId = null
        }
    }

    private fun updateCouponClaimStatus(couponId: Long) {
        allCoupons = allCoupons.filter { c -> c.id != couponId }
        filterCoupons()
    }
}
