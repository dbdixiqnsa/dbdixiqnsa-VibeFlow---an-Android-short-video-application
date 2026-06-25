package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ItemDecoration
import com.tiktok.android_app.adapter.CouponSelectAdapter
import com.tiktok.android_app.model.UserCoupon
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.network.CouponApi
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * 优惠券选择页面
 */
class CouponSelectActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ORDER_AMOUNT = "order_amount"
        const val EXTRA_SELECTED_COUPON_ID = "selected_coupon_id"
        const val REQUEST_CODE = 2001
        private const val NO_COUPON_INITIALLY = -1L  // 标记：初始时没有选择任何优惠券
    }

    private lateinit var tvDiscountInfo: TextView
    private lateinit var tvFinalAmount: TextView
    private lateinit var btnConfirm: TextView
    private lateinit var rvCoupons: RecyclerView

    private lateinit var couponAdapter: CouponSelectAdapter
    private var orderAmount: Double = 0.0
    private var selectedCouponId: Long? = null
    private var recommendedCouponId: Long? = null
    private var allCoupons: List<UserCoupon> = emptyList()
    // 标记：Activity 启动时是否传入了已选中的优惠券 ID
    // -1L 表示初始时没有选择任何优惠券（用户主动不用券）
    // >= 0 表示初始时有选中优惠券（来自确认订单页面）
    private var initialSelectedCouponId: Long = NO_COUPON_INITIALLY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_coupon_select)

        // 设置状态栏图标为黑色
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = true

        orderAmount = intent.getDoubleExtra(EXTRA_ORDER_AMOUNT, 0.0)
        val passedCouponId = intent.getLongExtra(EXTRA_SELECTED_COUPON_ID, -1L).takeIf { it > 0 }
        selectedCouponId = passedCouponId
        // 记录初始状态：-1L 表示没有传入（首次进入），passedCouponId 表示传入了（从确认订单页面返回）
        initialSelectedCouponId = passedCouponId ?: NO_COUPON_INITIALLY

        initViews()
        setupRecyclerView()
        loadCoupons()
    }

    private fun initViews() {
        findViewById<ImageView>(R.id.ivBack).setOnClickListener { finish() }

        tvDiscountInfo = findViewById(R.id.tvDiscountInfo)
        tvFinalAmount = findViewById(R.id.tvFinalAmount)
        btnConfirm = findViewById(R.id.btnConfirm)
        rvCoupons = findViewById(R.id.rvCoupons)

        // 确定按钮
        btnConfirm.setOnClickListener {
            val intent = Intent()
            selectedCouponId?.let { intent.putExtra(EXTRA_SELECTED_COUPON_ID, it) }
            setResult(RESULT_OK, intent)
            finish()
        }
    }

    private fun setupRecyclerView() {
        couponAdapter = CouponSelectAdapter(allCoupons, selectedCouponId, recommendedCouponId, orderAmount)
        rvCoupons.layoutManager = LinearLayoutManager(this)
        rvCoupons.adapter = couponAdapter

        // 添加优惠券之间的间距
        rvCoupons.addItemDecoration(object : ItemDecoration() {
            override fun getItemOffsets(
                outRect: android.graphics.Rect,
                view: View,
                parent: RecyclerView,
                state: RecyclerView.State
            ) {
                // 不需要额外的间距，item_coupon_select.xml 中已有 marginBottom
            }
        })

        couponAdapter.setOnCouponSelectedListener { coupon ->
            selectedCouponId = coupon?.id
            updateDiscountInfo()
        }

        couponAdapter.setOnCouponDeselectedListener {
            selectedCouponId = null
            updateDiscountInfo()
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun loadCoupons() {
        val api = ApiClient.getCouponApi()
        // 获取用户所有未使用的优惠券（未过期）
        api.getMyCoupons("UNUSED").enqueue(object : Callback<ApiResponse<List<UserCoupon>>> {
            override fun onResponse(call: Call<ApiResponse<List<UserCoupon>>>, response: Response<ApiResponse<List<UserCoupon>>>) {
                if (response.isSuccessful && response.body()?.code == 200) {
                    val rawCoupons = response.body()?.data ?: emptyList()

                    // 在 App 端计算优惠券是否可用（过滤掉已过期的）
                    allCoupons = rawCoupons.filter { coupon ->
                        // 永久有效的优惠券可用
                        if (coupon.isPermanent) return@filter true
                        // 非永久且无过期时间的直接过滤
                        if (coupon.expireAt.isNullOrBlank()) return@filter false
                        // 非永久的检查是否过期
                        !isCouponExpired(coupon.expireAt!!)
                    }.map { coupon ->
                        // 计算是否可用：未过期且订单金额达到门槛
                        val usable = if (coupon.isPermanent) {
                            coupon.thresholdAmount <= orderAmount
                        } else if (!coupon.expireAt.isNullOrBlank()) {
                            !isCouponExpired(coupon.expireAt!!) && coupon.thresholdAmount <= orderAmount
                        } else {
                            false
                        }
                        coupon.copy(isUsable = usable)
                    }

                    // 计算最优优惠券
                    recommendedCouponId = findBestCoupon(allCoupons)

                    // 只有当初始时已有选中优惠券，才自动选中推荐券（用于首次进入页面时自动选中）
                    // 如果初始时没有选择优惠券（用户主动不用券），即使有最优推荐也不自动选中
                    if (initialSelectedCouponId != NO_COUPON_INITIALLY && selectedCouponId == null && recommendedCouponId != null) {
                        selectedCouponId = recommendedCouponId
                    }

                    couponAdapter.updateData(allCoupons, selectedCouponId, recommendedCouponId)
                    updateDiscountInfo()
                } else {
                    UnifiedToast.showError(this@CouponSelectActivity, "加载优惠券失败", ColorTheme.DARK_TRANSPARENT)
                }
            }

            override fun onFailure(call: Call<ApiResponse<List<UserCoupon>>>, t: Throwable) {
                UnifiedToast.showError(this@CouponSelectActivity, "网络错误: ${t.message}", ColorTheme.DARK_TRANSPARENT)
            }
        })
    }

    /**
     * 检查优惠券是否已过期
     */
    private fun isCouponExpired(expireAt: String?): Boolean {
        if (expireAt.isNullOrBlank()) return false
        return try {
            val expireTime = if (expireAt.contains("T")) {
                // ISO 格式：2026-04-09T23:59:59
                java.time.LocalDateTime.parse(expireAt).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            } else {
                // 简单日期格式：2026-04-09
                java.time.LocalDate.parse(expireAt).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
            expireTime < System.currentTimeMillis()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 计算最优优惠券（实际减免金额最大的可用优惠券）
     */
    private fun findBestCoupon(coupons: List<UserCoupon>): Long? {
        return coupons
            .filter { it.isUsable }
            .maxByOrNull { calculateActualDiscount(it, orderAmount) }
            ?.id
    }

    private fun updateDiscountInfo() {
        if (!::couponAdapter.isInitialized) return
        val selected = couponAdapter.getSelectedCoupon()
        if (selected != null) {
            val discount = calculateActualDiscount(selected, orderAmount)
            val finalAmount = (orderAmount - discount).coerceAtLeast(0.0)
            tvDiscountInfo.text = "已优惠：¥${String.format("%.2f", discount)}"
            tvFinalAmount.text = "实付：¥${String.format("%.2f", finalAmount)}"
        } else {
            tvDiscountInfo.text = "未使用优惠券"
            tvFinalAmount.text = "实付：¥${String.format("%.2f", orderAmount)}"
        }
    }

    /**
     * 计算实际优惠金额
     * - 满减券：直接减免 discountValue 元
     * - 折扣券：订单金额 * (1 - discountValue)，最高不超过 maxDiscountAmount
     */
    private fun calculateActualDiscount(coupon: UserCoupon, orderAmount: Double): Double {
        val discount = if (coupon.couponType == "FULL_REDUCE") {
            // 满减券：直接减免指定金额
            coupon.discountValue
        } else {
            // 折扣券：订单金额 * (1 - 折扣率)
            var discountAmount = orderAmount * (1 - coupon.discountValue)
            // 如果有最高折扣上限，取较小值
            coupon.maxDiscountAmount?.let { maxAmount ->
                if (maxAmount > 0) {
                    discountAmount = discountAmount.coerceAtMost(maxAmount)
                }
            }
            discountAmount
        }
        // 保留最多2位小数
        return kotlin.math.round(discount * 100) / 100
    }
}
