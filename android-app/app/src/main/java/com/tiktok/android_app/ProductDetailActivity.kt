package com.tiktok.android_app

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.EditText
import android.view.inputmethod.InputMethodManager
import android.text.TextWatcher
import android.text.Editable
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import android.app.AlertDialog
import android.content.Intent
import androidx.viewpager2.widget.ViewPager2
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tiktok.android_app.utils.ImageLoader
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.ProductDetailResponse
import com.tiktok.android_app.network.AddCartRequest
import com.tiktok.android_app.network.CreateOrderRequest
import com.tiktok.android_app.utils.UnifiedToast
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import androidx.recyclerview.widget.RecyclerView
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.util.Log
import android.graphics.Rect
import com.tiktok.android_app.network.CreateOrderItem
import com.tiktok.android_app.network.ItemType
import com.tiktok.android_app.network.CouponApi
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.network.ClaimCouponRequest
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.MainActivity

class ProductDetailActivity : AppCompatActivity() {

    private lateinit var imgLarge: ImageView
    private lateinit var imagePager: ViewPager2
    private lateinit var pagerIndicator: LinearLayout
    private lateinit var swipeRefreshLayout: androidx.swiperefreshlayout.widget.SwipeRefreshLayout
    private lateinit var detailScrollView: NestedScrollView
    private lateinit var topTitleBar: LinearLayout
    private lateinit var topTitleText: TextView
    private lateinit var btnBackOverlay: ImageView
    private lateinit var titleTv: TextView
    private lateinit var subtitleTv: TextView
    private lateinit var priceTv: TextView
    private lateinit var skuSelectionText: TextView
    private lateinit var skuSelectionRow: LinearLayout
    private lateinit var btnAddCart: View
    private lateinit var btnBuyNow: View
    private lateinit var discountTv: TextView
    private lateinit var buyPillPrice: TextView
    private lateinit var buyPillSubtitle: TextView
    private lateinit var couponSection: View
    private lateinit var skuSection: View
    private lateinit var reviewList: LinearLayout
    private lateinit var reviewSection: View
    private lateinit var reviewHeader: TextView
    private lateinit var shopAvatar: ImageView
    private lateinit var shopName: TextView
    private lateinit var shopDesc: TextView
    private lateinit var btnEnterStore: View
    private lateinit var shopAvatarProgress: View
    private lateinit var shopPanel: View
    private lateinit var storeRecommendRv: RecyclerView
    private lateinit var storeRecommendEmptyView: TextView
    private lateinit var viewAllRecommendContainer: View
    private lateinit var viewAllStoreCategoryContainer: View
    private lateinit var recommendGridRv: RecyclerView
    private lateinit var recommendLoadingBar: View
    private var recommendPage: Int = 1
    private val recommendPageSize: Int = 10 // load 10 items once
    private var recommendLoading: Boolean = false
    private var recommendHasMore: Boolean = true
    private var lastScrollY: Int = 0 // 记录上一次的滚动位置，用于判断滚动方向
    private val loadMoreHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val loadMoreRunnable = Runnable {
        if (!recommendLoading && recommendHasMore) {
            val adapter = recommendGridRv.adapter as? ProductRecommendGridAdapter
            if (adapter != null && adapter.itemCount > 0) {
                android.util.Log.d("Recommend", "DELAYED LOAD: Executing delayed load after pause")
                recommendLoadingBar.visibility = View.VISIBLE
                loadRecommendPage()
            }
        }
    }
    // section tabs
    private lateinit var sectionTabs: View
    private lateinit var sectionTabsWrapper: View
    private lateinit var tabProduct: TextView
    private lateinit var tabReview: TextView
    private lateinit var tabDetail: TextView
    private lateinit var tabRecommend: TextView
    private lateinit var tabProductIndicator: View
    private lateinit var tabReviewIndicator: View
    private lateinit var tabDetailIndicator: View
    private lateinit var tabRecommendIndicator: View
    private lateinit var tabIndicatorMover: View
    // when true, scroll listener won't override tab indicator (used for click-initiated transitions)
    private var userInitiatedTabChange: Boolean = false
    private var clearUserInitiatedRunnable: Runnable? = null
    // 下面为新增的完整商品详情视图（在底部商品详情区域使用）
    private lateinit var productDetailImage: ImageView
    private lateinit var productDetailName: TextView
    private lateinit var productDetailSpec: TextView
    private lateinit var productDetailCategory: TextView
    private lateinit var productDetailPriceTv: TextView
    private lateinit var productDetailSubtitle: TextView
    private lateinit var productDetailDescription: TextView
    private lateinit var cartBadge: TextView
    private lateinit var productNotFoundView: LinearLayout
    private lateinit var productContentLayout: LinearLayout
    private lateinit var bottomActionBar: View
    private lateinit var bottomDivider: View
    private lateinit var btnBackToHome: Button
    // 新人优惠券弹窗
    private var couponPopupView: View? = null
    private var pendingCouponId: Long? = null

    // 分类网格推荐相关（已移除）

    private val api by lazy { ApiClient.createService(MallApi::class.java) }
    private var selectedSkuId: Long = 0
    private var productId: Long = 0
    private var currentProduct: ProductDetailResponse? = null
    private var hideShopPanel: Boolean = false
    // when user is required to login before completing an action (e.g., add to cart)
    private var pendingAddCart: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_product_detail)

        imgLarge = findViewById(R.id.productImageLarge)
        imagePager = findViewById(R.id.productImagePager)
        pagerIndicator = findViewById(R.id.pagerIndicator)
        swipeRefreshLayout = findViewById(R.id.swipeRefreshLayout)
        detailScrollView = findViewById(R.id.detailScrollView)
        topTitleBar = findViewById(R.id.topTitleBar)
        topTitleText = findViewById(R.id.topTitleText)
        btnBackOverlay = findViewById(R.id.btnBackOverlay)
        titleTv = findViewById(R.id.productTitle)
        subtitleTv = findViewById(R.id.productSubtitle)
        priceTv = findViewById(R.id.productPrice)
        skuSelectionRow = findViewById(R.id.skuSelectionRow)
        skuSelectionText = findViewById(R.id.skuSelectionText)
        btnAddCart = findViewById(R.id.btnAddCart)
        btnBuyNow = findViewById(R.id.buyPill)
        discountTv = findViewById(R.id.productDiscount)
        buyPillPrice = findViewById(R.id.buyPillPrice)
        buyPillSubtitle = findViewById(R.id.buyPillSubtitle)
        cartBadge = findViewById(R.id.cartBadge)
        productNotFoundView = findViewById(R.id.productNotFoundView)
        productContentLayout = findViewById(R.id.productContentLayout)
        bottomActionBar = findViewById(R.id.bottomActionBar)
        bottomDivider = findViewById(R.id.bottomDivider)
        btnBackToHome = findViewById(R.id.btnBackToHome)
        couponSection = findViewById(R.id.couponSection)
        skuSection = findViewById(R.id.skuSection)
        reviewList = findViewById(R.id.reviewList)
        reviewSection = findViewById(R.id.reviewSection)
        reviewHeader = findViewById(R.id.reviewHeader)
        shopAvatar = findViewById(R.id.shopAvatar)
        shopAvatarProgress = findViewById(R.id.shopAvatarProgress)
        shopName = findViewById(R.id.shopName)
        shopDesc = findViewById(R.id.shopDesc)
        btnEnterStore = findViewById(R.id.btnEnterStore)
        shopPanel = findViewById(R.id.shopPanel)
        viewAllStoreCategoryContainer = findViewById(R.id.viewAllStoreCategoryContainer)
        viewAllRecommendContainer = findViewById(R.id.viewAllRecommendContainer)
        storeRecommendRv = findViewById(R.id.storeRecommendRv)
        storeRecommendEmptyView = findViewById(R.id.storeRecommendEmptyView)
        storeRecommendRv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        storeRecommendRv.adapter = StoreRecommendAdapter(emptyList())
        // add item decoration to control inter-item spacing while keeping first/last close to edges
        storeRecommendRv.addItemDecoration(object : RecyclerView.ItemDecoration() {
            private fun dpToPx(dp: Int): Int {
                return (dp * resources.displayMetrics.density).toInt()
            }
            override fun getItemOffsets(outRect: android.graphics.Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                val pos = parent.getChildAdapterPosition(view)
                val space = dpToPx(6) // spacing between items
                if (pos <= 0) {
                    outRect.left = 0
                } else {
                    outRect.left = space
                }
                // no extra right offset; RecyclerView paddingRight controls right inset
                outRect.right = 0
            }
        })

        // 初始化“你可能还会喜欢”网格区（两列）
        try {
            recommendGridRv = findViewById(R.id.recommendGridRv)
            recommendGridRv.layoutManager = GridLayoutManager(this, 2)
            recommendGridRv.adapter = ProductRecommendGridAdapter(emptyList())
            // when placed inside NestedScrollView, disable nested scrolling so RecyclerView expands and measures correctly
            recommendGridRv.isNestedScrollingEnabled = false
            recommendGridRv.setHasFixedSize(false)
            recommendGridRv.addItemDecoration(object : RecyclerView.ItemDecoration() {
                private fun dpToPx(dp: Int): Int {
                    return (dp * resources.displayMetrics.density).toInt()
                }
                override fun getItemOffsets(outRect: android.graphics.Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                    val pos = parent.getChildAdapterPosition(view)
                    if (pos == RecyclerView.NO_POSITION) return
                    val space = dpToPx(4)
                    val layoutManager = parent.layoutManager as? GridLayoutManager
                    val spanCount = layoutManager?.spanCount ?: 2
                    val column = pos % spanCount
                    // left edge item: no left padding; right edge item: no right padding
                    outRect.top = space / 2
                    outRect.bottom = space / 2
                    if (column == 0) {
                        outRect.left = 0
                        outRect.right = space / 2
                    } else if (column == spanCount - 1) {
                        outRect.left = space / 2
                        outRect.right = 0
                    } else {
                        outRect.left = space / 2
                        outRect.right = space / 2
                    }
                }
            })
        } catch (_: Exception) {}
        // loading indicator view
        recommendLoadingBar = findViewById(R.id.recommendLoadingBar)
        // section tabs bind (wrapper controls visibility)
        sectionTabs = findViewById(R.id.sectionTabs)
        sectionTabsWrapper = findViewById(R.id.sectionTabsWrapper)
        tabProduct = findViewById(R.id.tabProduct)
        tabReview = findViewById(R.id.tabReview)
        tabDetail = findViewById(R.id.tabDetail)
        tabRecommend = findViewById(R.id.tabRecommend)
        tabProductIndicator = findViewById(R.id.tabProductIndicator)
        tabReviewIndicator = findViewById(R.id.tabReviewIndicator)
        tabDetailIndicator = findViewById(R.id.tabDetailIndicator)
        tabRecommendIndicator = findViewById(R.id.tabRecommendIndicator)
        tabIndicatorMover = findViewById(R.id.tabIndicatorMover)

        // click listeners: scroll to target sections
        findViewById<View>(R.id.tabProductContainer).setOnClickListener {
            // immediately reflect active visuals and animate indicator, then scroll to top
            setActiveTabImmediate(0)
            try {
                detailScrollView.post {
                    detailScrollView.smoothScrollTo(0, 0)
                }
            } catch (_: Exception) {}
        }
        findViewById<View>(R.id.tabReviewContainer).setOnClickListener {
            setActiveTabImmediate(1)
            scrollToSection(findViewById(R.id.reviewSection))
        }
        findViewById<View>(R.id.tabDetailContainer).setOnClickListener {
            setActiveTabImmediate(2)
            scrollToSection(findViewById(R.id.productFullDetailSection))
        }
        findViewById<View>(R.id.tabRecommendContainer).setOnClickListener {
            setActiveTabImmediate(3)
            scrollToSection(findViewById(R.id.youMayLikeSection))
        }

        // bind new product detail bottom views
        productDetailImage = findViewById(R.id.productDetailImage)
        productDetailName = findViewById(R.id.productDetailName)
        productDetailSpec = findViewById(R.id.productDetailSpec)
        productDetailCategory = findViewById(R.id.productDetailCategory)
        productDetailPriceTv = findViewById(R.id.productDetailPrice)
        productDetailSubtitle = findViewById(R.id.productDetailSubtitle)
        productDetailDescription = findViewById(R.id.productDetailDescription)

        productId = intent.getLongExtra("productId", 0L)
        if (productId == 0L) {
            // Try alternative keys (some callers may pass string extras or different names)
            val altIdStr = intent.getStringExtra("productIdStr") ?: intent.getStringExtra("product_id") ?: intent.getStringExtra("id")
            if (!altIdStr.isNullOrBlank()) {
                try {
                    productId = altIdStr.toLong()
                } catch (_: Exception) {}
            } else {
                // try numeric extras under other keys
                val altIdLong = intent.getLongExtra("id", 0L)
                if (altIdLong != 0L) productId = altIdLong
            }
        }
        if (productId == 0L) {
            UnifiedToast.showError(this, "商品ID 缺失", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
            finish()
            return
        }
        // detect if opened from store page or caller explicitly requested hiding shop panel (e.g., opened from home)
        hideShopPanel = intent.getBooleanExtra("fromStore", false) || intent.getBooleanExtra("hideShopPanel", false)

        loadProduct(productId)

        // SKU selection row opens selection dialog
        skuSelectionRow.setOnClickListener {
            // show bottom sheet with SKUs if product loaded
            val skus = currentProduct?.skus ?: emptyList()
            if (skus.isNotEmpty()) {
                showSkuBottomSheet(skus)
            } else {
                UnifiedToast.showInfo(this, "暂无规格可选", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
            }
        }

        // overlay icon listeners
        btnBackOverlay.setOnClickListener { finish() }

        // 商品不存在时的返回首页按钮
        btnBackToHome.setOnClickListener {
            // 返回首页（关闭当前页面）
            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            startActivity(intent)
            finish()
        }

        // product detail top cart icon -> open CartActivity
        try {
            val btnCartIcon = findViewById<ImageView>(R.id.btnCartIcon)
            btnCartIcon?.setOnClickListener {
                // 检查登录状态
                val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
                val token = prefs.getString("user_token", null)
                val userId = token?.let {
                    try {
                        JwtUtils.getUserIdFromToken(it)
                    } catch (e: Exception) {
                        0L
                    }
                } ?: 0L

                if (userId <= 0) {
                    // 未登录，提示用户
                    UnifiedToast.showCenter(this, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }

                // 已登录，打开购物车页面
                try {
                    val intent = Intent(this, CartActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    UnifiedToast.showError(this, "无法打开购物车：${e.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            }
        } catch (_: Exception) {}
        // bottom bar store icon (进店) - open StoreActivity if store available
        try {
            val btnStoreIcon = findViewById<View>(R.id.btnStore)
            btnStoreIcon?.setOnClickListener {
                val sid = currentProduct?.storeId ?: 0L
                if (sid != 0L) {
                    val intent = Intent(this, StoreActivity::class.java)
                    intent.putExtra("storeId", sid)
                    intent.putExtra("storeName", currentProduct?.storeName ?: "")
                    intent.putExtra("storeLogoUrl", currentProduct?.storeLogoUrl ?: "")
                    intent.putExtra("storeDescription", currentProduct?.storeDescription ?: "")
                    startActivity(intent)
                } else {
                    UnifiedToast.showInfo(this, "店铺信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            }
        } catch (_: Exception) {}
        // bottom bar customer service - open StoreActivity for contact
        try {
            val btnCustomer = findViewById<View>(R.id.btnCustomer)
            btnCustomer?.setOnClickListener {
                val sid = currentProduct?.storeId ?: 0L
                if (sid != 0L) {
                    val intent = Intent(this, StoreActivity::class.java)
                    intent.putExtra("storeId", sid)
                    intent.putExtra("storeName", currentProduct?.storeName ?: "")
                    intent.putExtra("storeLogoUrl", currentProduct?.storeLogoUrl ?: "")
                    intent.putExtra("storeDescription", currentProduct?.storeDescription ?: "")
                    intent.putExtra("openContact", true)
                    startActivity(intent)
                } else {
                    UnifiedToast.showInfo(this, "店铺信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            }
        } catch (_: Exception) {}
        findViewById<View>(R.id.topBackBtn).setOnClickListener { finish() }
        findViewById<View>(R.id.topSearchBtn).setOnClickListener {
            UnifiedToast.showInfo(this, "搜索（占位）", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
        }

        couponSection.setOnClickListener {
            claimNewUserCoupon()
        }

        // populate mock reviews (shop panel will be populated after product load)
        populateMockReviews()

        // top title bar show/hide on scroll
        detailScrollView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            // 计算滚动方向和距离
            val dy = scrollY - lastScrollY
            lastScrollY = scrollY

            val dp = resources.displayMetrics.density
            val threshold = (150 * dp).toInt() // show after scrolling down ~150dp
            if (scrollY > threshold) {
                if (topTitleBar.visibility != View.VISIBLE) {
                    topTitleBar.translationY = -topTitleBar.height.toFloat()
                    topTitleBar.alpha = 0f
                    topTitleBar.visibility = View.VISIBLE
                    topTitleBar.animate().translationY(0f).alpha(1f).setDuration(220).start()
                    // set status bar icons to dark (black) when title bar is visible
                    try {
                        WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
                    } catch (_: Exception) {}
                    // also show section tabs wrapper
                    try {
                        sectionTabsWrapper.translationY = -sectionTabsWrapper.height.toFloat()
                        sectionTabsWrapper.alpha = 0f
                        sectionTabsWrapper.visibility = View.VISIBLE
                        sectionTabsWrapper.animate().translationY(0f).alpha(1f).setDuration(220).start()
                        // position indicator under "商品" by default immediately
                        try { positionIndicatorImmediately(0) } catch (_: Exception) {}
                    } catch (_: Exception) {}
                }
            } else {
                if (topTitleBar.visibility == View.VISIBLE) {
                    topTitleBar.animate().translationY(-topTitleBar.height.toFloat()).alpha(0f).setDuration(180).withEndAction {
                        topTitleBar.visibility = View.GONE
                    }.start()
                    // restore status bar icons to light (white) when title bar hidden
                    try {
                        WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = false
                    } catch (_: Exception) {}
                    // also hide section tabs wrapper
                    try {
                        sectionTabsWrapper.animate().translationY(-sectionTabsWrapper.height.toFloat()).alpha(0f).setDuration(180).withEndAction {
                            sectionTabsWrapper.visibility = View.GONE
                        }.start()
                    } catch (_: Exception) {}
                }
            }
            // update active tab based on scroll position
            try {
                updateActiveTabForScroll(scrollY)
            } catch (_: Exception) {}

            // check if we need to load more recommendations when user pulls up at the bottom
            try {
                val scrollViewHeight = detailScrollView.height
                val scrollViewContentHeight = detailScrollView.getChildAt(0)?.height ?: 0
                val scrollExtent = scrollY + scrollViewHeight
                val distanceToBottom = scrollViewContentHeight - scrollExtent

                // Debug logging
                android.util.Log.d("ScrollDebug", "scrollY=$scrollY, height=$scrollViewHeight, contentHeight=$scrollViewContentHeight, extent=$scrollExtent, distanceToBottom=$distanceToBottom, dy=$dy, loading=$recommendLoading, hasMore=$recommendHasMore")

                // 如果正在加载或没有更多内容，取消任何待处理的延迟加载
                if (recommendLoading || !recommendHasMore) {
                    loadMoreHandler.removeCallbacks(loadMoreRunnable)
                    return@setOnScrollChangeListener
                }

                // check if we're at or near the bottom (within 100dp tolerance for pull-up gesture)
                val bottomThreshold = (100 * resources.displayMetrics.density).toInt()
                if (distanceToBottom <= bottomThreshold && dy > 0) {
                    // check if we have items and can load more
                    val adapter = recommendGridRv.adapter as? ProductRecommendGridAdapter
                    if (adapter != null && adapter.itemCount > 0) {
                        // 取消之前的延迟任务（如果有的话）
                        loadMoreHandler.removeCallbacks(loadMoreRunnable)
                        // 启动新的延迟加载任务（停顿800ms后再加载）
                        android.util.Log.d("Recommend", "SCHEDULING DELAYED LOAD: At bottom (distance=$distanceToBottom), will load after pause...")
                        loadMoreHandler.postDelayed(loadMoreRunnable, 800)
                    }
                } else {
                    // 如果不在底部区域，取消任何待处理的延迟加载
                    loadMoreHandler.removeCallbacks(loadMoreRunnable)
                }
            } catch (e: Exception) {
                android.util.Log.e("ScrollDebug", "Error in scroll listener", e)
                // 发生错误时也取消延迟任务
                loadMoreHandler.removeCallbacks(loadMoreRunnable)
            }
        }

        // 设置下拉刷新
        swipeRefreshLayout.setOnRefreshListener {
            // 重新加载商品详情和推荐商品
            loadProduct(productId)
        }
        // 设置刷新指示器的颜色
        swipeRefreshLayout.setColorSchemeResources(
            android.R.color.holo_blue_bright,
            android.R.color.holo_green_light,
            android.R.color.holo_orange_light,
            android.R.color.holo_red_light
        )


        btnAddCart.setOnClickListener {
            // If there are SKUs available and none selected, require selection.
            val hasSkus = !(currentProduct?.skus.isNullOrEmpty())
            if (selectedSkuId == 0L && hasSkus) {
                UnifiedToast.showCenter(this, "请选择规格", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 检查登录状态
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val token = prefs.getString("user_token", null)
            val userId = token?.let {
                try {
                    JwtUtils.getUserIdFromToken(it)
                } catch (e: Exception) {
                    0L
                }
            } ?: 0L

            if (userId <= 0) {
                UnifiedToast.showCenter(this, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // show SKU bottom sheet allowing quantity change; even when there are no SKUs we show a sheet with the default spec
            val skus = currentProduct?.skus ?: emptyList()
            showSkuBottomSheet(skus)
        }

        // 立即购买 -> 弹出规格选择面板（无论有没有 SKU 都弹出，和加入购物车一致）
        btnBuyNow.setOnClickListener {
            // 检查登录状态
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val token = prefs.getString("user_token", null)
            val userId = token?.let {
                try {
                    JwtUtils.getUserIdFromToken(it)
                } catch (e: Exception) {
                    0L
                }
            } ?: 0L

            if (userId <= 0) {
                UnifiedToast.showCenter(this, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 弹出规格选择面板（和无 SKU 商品的加入购物车逻辑一致）
            val skus = currentProduct?.skus ?: emptyList()
            showSkuBottomSheetForBuy(skus)
            return@setOnClickListener
        }

    }

    /**
     * 更新购物车红点徽章，显示购物车中商品项的数量
     */
    private fun updateCartBadge() {
        try {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val userIdStr = prefs.getString("user_id", "") ?: ""

            // 未登录时直接隐藏红点
            if (userIdStr.isBlank()) {
                cartBadge.visibility = View.GONE
                return
            }

            val userId = userIdStr.toLongOrNull() ?: run {
                cartBadge.visibility = View.GONE
                return
            }

            if (userId == 0L) {
                cartBadge.visibility = View.GONE
                return
            }

            api.getCart(userId).enqueue(object : Callback<Map<String, Any>> {
                override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                    try {
                        val body = response.body()
                        val itemsAny = body?.get("items") as? List<*>
                        val itemCount = itemsAny?.size ?: 0

                        if (itemCount > 0) {
                            cartBadge.visibility = View.VISIBLE
                            cartBadge.text = if (itemCount > 99) "99+" else itemCount.toString()
                        } else {
                            cartBadge.visibility = View.GONE
                        }
                    } catch (e: Exception) {
                        cartBadge.visibility = View.GONE
                    }
                }

                override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                    cartBadge.visibility = View.GONE
                }
            })
        } catch (e: Exception) {
            cartBadge.visibility = View.GONE
        }
    }

    override fun onResume() {
        super.onResume()
        // 更新购物车红点
        updateCartBadge()
        // if user returned from login and there is a pending add-to-cart action, retry
        if (pendingAddCart) {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val userIdStr = prefs.getString("user_id", "") ?: ""
            val userId = userIdStr.toLongOrNull()
            if (userId != null && userId != 0L && selectedSkuId != 0L) {
                pendingAddCart = false
                performAddCart(userId, selectedSkuId, 1, null)
            } else if (userId != null && userId != 0L && (currentProduct?.skus.isNullOrEmpty() == true)) {
                // pending add for product without SKUs
                pendingAddCart = false
                performAddCart(userId, 0L, 1, productId)
            }
        }
    }

    private fun performAddCart(userId: Long, skuId: Long, quantity: Int, productId: Long? = null) {
        try {
            val req = AddCartRequest(userId = userId, skuId = skuId, quantity = quantity, productId = productId)
            api.addCartItem(req).enqueue(object : Callback<Any> {
                override fun onResponse(call: Call<Any>, response: Response<Any>) {
                    if (response.isSuccessful) {
                        UnifiedToast.showSuccessCenter(this@ProductDetailActivity, "已加入购物车", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                        // 更新购物车红点
                        updateCartBadge()
                    } else {
                        if (response.code() == 401) {
                            // auth problem: prompt login
                            UnifiedToast.showCenter(this@ProductDetailActivity, "登录已过期，请重新登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                            pendingAddCart = true
                            try {
                                val intent = Intent(this@ProductDetailActivity, LoginActivity::class.java)
                                startActivity(intent)
                            } catch (_: Exception) {}
                        } else {
                            UnifiedToast.showErrorCenter(this@ProductDetailActivity, "加入购物车失败：${response.code()}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                        }
                    }
                }

                override fun onFailure(call: Call<Any>, t: Throwable) {
                    UnifiedToast.showErrorCenter(this@ProductDetailActivity, "加入购物车失败：${t.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            })
        } catch (e: Exception) {
            UnifiedToast.showErrorCenter(this@ProductDetailActivity, "加入购物车失败：${e.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
        }

    }

    /**
     * 先加入购物车，成功后直接跳转到结算页面
     */
    private fun performAddCartThenCheckout(userId: Long, skuId: Long, quantity: Int, productId: Long?) {
        try {
            val req = AddCartRequest(userId = userId, skuId = skuId, quantity = quantity, productId = productId)
            api.addCartItem(req).enqueue(object : Callback<Any> {
                override fun onResponse(call: Call<Any>, response: Response<Any>) {
                    if (response.isSuccessful) {
                        // 更新购物车红点
                        updateCartBadge()

                        // 获取价格和规格信息
                        val effectiveSkus = if (currentProduct?.skus.isNullOrEmpty()) {
                            listOf(com.tiktok.android_app.network.ProductSkuDto(0L, null, null, currentProduct?.basePrice ?: "0", null))
                        } else {
                            currentProduct?.skus ?: emptyList()
                        }
                        val sku = effectiveSkus.firstOrNull { it.id == skuId }
                        val skuPrice = sku?.price ?: currentProduct?.basePrice ?: "0"
                        val label = sku?.let { formatSkuLabel(it) } ?: ""
                        val specText = if (label.isNotBlank()) label else "默认规格"

                        // 从 currentProduct.images 中提取第一张图片 URL
                        var imageUrl = ""
                        try {
                            val images = currentProduct?.images
                            if (!images.isNullOrEmpty()) {
                                for (m in images) {
                                    val url = when {
                                        m.containsKey("url") -> m["url"]?.toString()
                                        m.containsKey("src") -> m["src"]?.toString()
                                        m.containsKey("image") -> m["image"]?.toString()
                                        else -> null
                                    }
                                    if (!url.isNullOrBlank()) {
                                        imageUrl = url
                                        break
                                    }
                                }
                            }
                        } catch (_: Exception) {}

                        val storeNameStr = try { shopName.text.toString().ifEmpty { "店铺" } } catch (_: Exception) { "店铺" }

                        // 构建结算商品数据，传递给 CheckoutActivity
                        val itemJson = org.json.JSONObject().apply {
                            put("id", 0L)
                            if (skuId > 0) {
                                put("skuId", skuId)
                            } else {
                                put("skuId", org.json.JSONObject.NULL)
                            }
                            put("productId", currentProduct?.id ?: 0L)
                            put("quantity", quantity)
                            put("price", skuPrice)
                            put("productName", currentProduct?.title ?: "商品")
                            put("storeName", storeNameStr)
                            put("imageUrl", imageUrl)
                            put("spec", specText)
                        }
                        val itemsJson = org.json.JSONArray().put(itemJson).toString()

                        // 直接跳转到结算页面
                        val intent = Intent(this@ProductDetailActivity, CheckoutActivity::class.java)
                        intent.putExtra("checkout_items", itemsJson)
                        startActivity(intent)
                    } else {
                        if (response.code() == 401) {
                            try {
                                val intent = Intent(this@ProductDetailActivity, LoginActivity::class.java)
                                startActivity(intent)
                            } catch (_: Exception) {}
                        } else {
                            UnifiedToast.showErrorCenter(this@ProductDetailActivity, "加入购物车失败：${response.code()}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                        }
                    }
                }

                override fun onFailure(call: Call<Any>, t: Throwable) {
                    UnifiedToast.showErrorCenter(this@ProductDetailActivity, "加入购物车失败：${t.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                }
            })
        } catch (e: Exception) {
            UnifiedToast.showErrorCenter(this@ProductDetailActivity, "加入购物车失败：${e.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
        }
    }

    private fun loadProduct(id: Long) {
        api.getProduct(id).enqueue(object : Callback<ProductDetailResponse> {
            override fun onResponse(call: Call<ProductDetailResponse>, response: Response<ProductDetailResponse>) {
                swipeRefreshLayout.isRefreshing = false

                // 处理 404 商品不存在
                if (response.code() == 404) {
                    showProductNotFound()
                    return
                }

                val body = response.body()
                if (body == null) {
                    // response body null
                    UnifiedToast.showErrorCenter(this@ProductDetailActivity, "获取商品数据失败", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    finish()
                    return
                }
                try {
                    android.util.Log.d("ProductDetail", "loadProduct: productId=$id skus_count=${body.skus?.size ?: 0}")
                } catch (_: Exception) {}
                titleTv.text = body.title
                try { topTitleText.text = body.title } catch (_: Exception) {}
                val subtitle = body.subtitle ?: ""
                if (subtitle.isBlank()) {
                    subtitleTv.visibility = View.GONE
                } else {
                    subtitleTv.visibility = View.VISIBLE
                    subtitleTv.text = subtitle
                }
                // default price display: use product basePrice
                priceTv.text = "¥${body.basePrice}"
                // images: setup pager if available
                val imageUrls = mutableListOf<String>()
                try {
                    if (!body.images.isNullOrEmpty()) {
                        for (m in body.images) {
                            // images may be List<Map<String, Any>> where each map has "url" or "src"
                            val url = when {
                                m.containsKey("url") -> m["url"]?.toString()
                                m.containsKey("src") -> m["src"]?.toString()
                                m.containsKey("image") -> m["image"]?.toString()
                                else -> null
                            }
                            if (!url.isNullOrBlank()) imageUrls.add(url)
                        }
                    }
                } catch (_: Exception) {}
                if (imageUrls.isEmpty() && !body.images.isNullOrEmpty()) {
                    // fallback: try to stringify maps
                    for (m in body.images ?: emptyList()) {
                        imageUrls.add(m.values.firstOrNull()?.toString() ?: "")
                    }
                }
                if (imageUrls.isEmpty() && body.images == null) {
                    // no remote images; leave default imgLarge visible
                    imgLarge.visibility = View.VISIBLE
                } else {
                    imgLarge.visibility = View.GONE
                    imagePager.adapter = ImagePagerAdapter(imageUrls)
                    setupIndicator(imageUrls.size)
                    imagePager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                        override fun onPageSelected(position: Int) {
                            super.onPageSelected(position)
                            updateIndicator(position)
                        }
                    })
                }

                // store current product for later SKU lookups (always set regardless of SKU count)
                currentProduct = body
                // populate the newly added bottom product detail area
                try {
                    productDetailName.text = body.title
                    // 副标题：后端 subtitle 可能为空，若为空则隐藏
                    val subtitleText = body.subtitle
                    if (!subtitleText.isNullOrBlank()) {
                        productDetailSubtitle.visibility = View.VISIBLE
                        productDetailSubtitle.text = subtitleText
                    } else {
                        productDetailSubtitle.visibility = View.GONE
                    }

                    // 详情描述：若存在则显示，多行
                    val descText = body.description
                    if (!descText.isNullOrBlank()) {
                        productDetailDescription.visibility = View.VISIBLE
                        productDetailDescription.text = descText
                    } else {
                        productDetailDescription.visibility = View.GONE
                    }

                    // prefer backend-provided category name; if missing, try to resolve by type/id
                    val providedName = body.categoryName
                    if (!providedName.isNullOrBlank()) {
                        productDetailCategory.text = "分类：$providedName"
                    } else {
                        // fallback: attempt to resolve via API depending on categoryType
                        val cid = body.categoryId
                        val ctype = body.categoryType
                        if (ctype == "store" && cid != null && body.storeId != null) {
                            productDetailCategory.text = "分类：加载中..."
                            api.getCategoriesByStore(body.storeId!!).enqueue(object : retrofit2.Callback<Map<String, Any>> {
                                override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                                    try {
                                        val data = response.body()?.get("data") as? List<*>
                                        val match = data?.firstOrNull { item ->
                                            val m = item as? Map<*, *>
                                            val candidate = try {
                                                when (val v = m?.get("categoryId") ?: m?.get("id")) {
                                                    is Number -> v.toLong()
                                                    is String -> v.toLongOrNull() ?: v.toDoubleOrNull()?.toLong()
                                                    else -> null
                                                }
                                            } catch (_: Exception) { null }
                                            candidate == cid
                                        } as? Map<*, *>
                                        val name = match?.get("name")?.toString()
                                        productDetailCategory.text = "分类：" + (name ?: cid.toString())
                                    } catch (_: Exception) {
                                        productDetailCategory.text = "分类：$cid"
                                    }
                                }
                                override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                                    productDetailCategory.text = "分类：$cid"
                                }
                            })
                        } else if ((ctype == "admin" || ctype == "system") && cid != null) {
                            productDetailCategory.text = "分类：加载中..."
                            api.getMallSystemCategories().enqueue(object : retrofit2.Callback<Map<String, Any>> {
                                override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                                    try {
                                        val data = response.body()?.get("data") as? List<*>
                                        val match = data?.firstOrNull { item ->
                                            (item as? Map<*, *>)?.get("id")?.toString() == cid.toString()
                                        } as? Map<*, *>
                                        val name = match?.get("name")?.toString()
                                        productDetailCategory.text = "分类：" + (name ?: cid.toString())
                                    } catch (_: Exception) {
                                        productDetailCategory.text = "分类：$cid"
                                    }
                                }
                                override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                                    productDetailCategory.text = "分类：$cid"
                                }
                            })
                        } else {
                            // unknown type or missing id — show raw id if present
                            productDetailCategory.text = "分类：" + (cid?.toString() ?: "-")
                        }
                    }
                    // show first image if available
                    val firstImage = imageUrls.firstOrNull() ?: ""
                    if (!firstImage.isNullOrBlank()) {
                        try {
                            ImageLoader.loadImage(this@ProductDetailActivity, firstImage, productDetailImage)
                        } catch (_: Exception) {
                            productDetailImage.setImageResource(com.tiktok.android_app.R.drawable.goods)
                        }
                    } else {
                        productDetailImage.setImageResource(com.tiktok.android_app.R.drawable.goods)
                    }
                    // price display: prefer selected SKU price, fallback to basePrice
                    val displayPrice = if (selectedSkuId != 0L) {
                        body.skus?.firstOrNull { it.id == selectedSkuId }?.price ?: body.basePrice
                    } else {
                        body.basePrice
                    }
                    productDetailPriceTv.text = "价格：¥$displayPrice"
                    // spec: if SKU selected show label, else show first sku or placeholder
                    val specLabel = if (!body.skus.isNullOrEmpty()) {
                        if (selectedSkuId != 0L) {
                            body.skus?.firstOrNull { it.id == selectedSkuId }?.let { formatSkuLabel(it) } ?: formatSkuLabel(body.skus!!.first())
                        } else {
                            // default to first SKU if available
                            body.skus?.firstOrNull()?.let { formatSkuLabel(it) } ?: "-"
                        }
                    } else {
                        // no SKUs: show baseline default spec
                        "默认规格"
                    }
                    productDetailSpec.text = "当前规格：$specLabel"
                } catch (_: Exception) {}

                val firstSku = body.skus?.firstOrNull()
                if (!body.skus.isNullOrEmpty()) {
                    // set up selection options and select the first SKU by default so UI shows SKU price
                    val options = body.skus.map { sku -> Pair(sku.id, formatSkuLabel(sku)) }
                    skuSelectionRow.tag = options
                    if (options.isNotEmpty()) {
                        // updateSelectionWithSku will set priceTv / discountTv / buyPillPrice appropriately
                        updateSelectionWithSku(options[0].first, options[0].second)
                    }
                    // keep buy pill subtitle text (shipping)
                    buyPillSubtitle.text = "现在下单 立享折扣"
                    try { skuSection.visibility = View.VISIBLE } catch (_: Exception) {}
                } else {
                    buyPillSubtitle.text = "现在下单 快速送达"
                    try { skuSection.visibility = View.GONE } catch (_: Exception) {}
                    // when there are no SKUs, show product base price on buy pill
                    try {
                        priceTv.text = "¥${body.basePrice}"
                        discountTv.visibility = View.GONE
                        buyPillPrice.text = "¥${body.basePrice}"
                        // set default spec display for products without SKUs
                        skuSelectionText.text = "已选：默认规格"
                        productDetailSpec.text = "当前规格：默认规格"
                    } catch (_: Exception) {}
                }

                // populate shop panel now that product data is available (always call regardless of SKU count)
                populateShopPanel()
                // 检查新用户优惠券
                checkNewUserCoupon()
                // populate store recommendations (use store-provided list if available; fallback to mock)
                populateStoreRecommendations(body)
                // populate category-based recommendations grid (you may also like)
                populateRecommendGrid(body)

                // 停止下拉刷新动画
                swipeRefreshLayout.isRefreshing = false
            }
            override fun onFailure(call: Call<ProductDetailResponse>, t: Throwable) {
                // network failure when fetching product
                UnifiedToast.showError(this@ProductDetailActivity, "加载商品失败：${t.message}", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                // 停止下拉刷新动画
                swipeRefreshLayout.isRefreshing = false
            }
        })
    }

    /**
     * 显示商品不存在视图，隐藏正常商品内容
     */
    private fun showProductNotFound() {
        productNotFoundView.visibility = View.VISIBLE
        swipeRefreshLayout.visibility = View.GONE
        bottomActionBar.visibility = View.GONE
        bottomDivider.visibility = View.GONE
        topTitleText.text = "商品不存在"
        swipeRefreshLayout.isRefreshing = false
        // 设置状态栏图标为黑色
        try {
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = true
        } catch (_: Exception) {}
    }

    private fun scrollToSection(target: View) {
        try {
            // smooth scroll to target's top position within the NestedScrollView
            detailScrollView.post {
                val y = target.top
                // offset so content sits below the top title bar when visible
                val offset = if (topTitleBar.visibility == View.VISIBLE) topTitleBar.height + sectionTabs.height else 0
                detailScrollView.smoothScrollTo(0, y - offset)
            }
        } catch (e: Exception) {}
    }

    private fun updateActiveTabForScroll(scrollY: Int) {
        // if user just clicked a tab, avoid overriding until auto-clear
        if (userInitiatedTabChange) return

        try {
            val topTitleBarView = findViewById<View>(R.id.topTitleBar)
            val sectionTabsWrapperView = findViewById<View>(R.id.sectionTabsWrapper)
            val reviewSection = findViewById<View>(R.id.reviewSection)
            val detailSection = findViewById<View>(R.id.productFullDetailSection)
            val recommendSection = findViewById<View>(R.id.youMayLikeSection)

            // 获取各个区域的全局位置
            val reviewRect = Rect()
            reviewSection.getGlobalVisibleRect(reviewRect)

            val detailRect = Rect()
            detailSection.getGlobalVisibleRect(detailRect)

            val recommendRect = Rect()
            recommendSection.getGlobalVisibleRect(recommendRect)

            // 计算触发位置的边界（考虑标题栏和标签栏的高度）
            // 指示器位置 = topTitleBar底部 + sectionTabsWrapper高度 - 6dp (marginBottom)
            val dp = resources.displayMetrics.density
            val indicatorMarginBottom = (6 * dp).toInt()

            // 获取标题栏底部位置（使用实际测量的高度）
            val titleBarBottom = if (topTitleBarView.visibility == View.VISIBLE) {
                // 标题栏可见时，使用其实际底部位置
                val titleBarRect = Rect()
                topTitleBarView.getGlobalVisibleRect(titleBarRect)
                titleBarRect.bottom
            } else {
                // 标题栏隐藏时，使用其高度作为偏移
                scrollY + topTitleBarView.height
            }

            // 计算标签栏底部指示器位置
            val tabsWrapperBottom = if (sectionTabsWrapperView.visibility == View.VISIBLE) {
                val tabsRect = Rect()
                sectionTabsWrapperView.getGlobalVisibleRect(tabsRect)
                tabsRect.bottom - indicatorMarginBottom
            } else {
                // 标签栏隐藏时，使用其高度作为偏移
                scrollY + topTitleBarView.height + sectionTabsWrapperView.height - indicatorMarginBottom
            }

            // 触发位置：区域的顶部到达指示器位置时切换标签
            val triggerY = tabsWrapperBottom

            // 判断逻辑：
            // 当区域的顶部接触到或超过触发位置时，切换到对应标签
            // 从下到上判断，确保底部的区域优先级更高
            val activeTabIndex = when {
                // 推荐区域接触到触发位置 → 推荐标签
                recommendRect.top <= triggerY -> 3
                // 详情区域接触到触发位置 → 详情标签
                detailRect.top <= triggerY -> 2
                // 评价区域接触到触发位置 → 评价标签
                reviewRect.top <= triggerY -> 1
                // 否则 → 商品标签
                else -> 0
            }

            setActiveTabImmediate(activeTabIndex)

        } catch (e: Exception) {
            // 出错时使用备用逻辑
            try {
                val reviewTop = findViewById<View>(R.id.reviewSection).top
                val detailTop = findViewById<View>(R.id.productFullDetailSection).top
                val recommendTop = findViewById<View>(R.id.youMayLikeSection).top

                val topBarHeight = if (topTitleBar.visibility == View.VISIBLE) topTitleBar.height else 0
                val tabsHeight = if (sectionTabsWrapper.visibility == View.VISIBLE) sectionTabsWrapper.height else 0
                val indicatorScreenY = topBarHeight + tabsHeight
                val triggerY = scrollY + indicatorScreenY

                when {
                    triggerY >= recommendTop -> setActiveTabImmediate(3)
                    triggerY >= detailTop -> setActiveTabImmediate(2)
                    triggerY >= reviewTop -> setActiveTabImmediate(1)
                    else -> setActiveTabImmediate(0)
                }
            } catch (_: Exception) {}
        }
    }

    private fun setActiveTab(index: Int) {
        try {
            // reset all
            tabProduct.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
            tabReview.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
            tabDetail.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
            tabRecommend.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
            // keep legacy small indicators hidden; we'll use moving indicator
            tabProductIndicator.visibility = View.GONE
            tabReviewIndicator.visibility = View.GONE
            tabDetailIndicator.visibility = View.GONE
            tabRecommendIndicator.visibility = View.GONE

            when (index) {
                0 -> {
                    tabProduct.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
                    animateTabIndicatorToIndex(0)
                }
                1 -> {
                    tabReview.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
                    animateTabIndicatorToIndex(1)
                }
                2 -> {
                    tabDetail.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
                    animateTabIndicatorToIndex(2)
                }
                3 -> {
                    tabRecommend.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
                    animateTabIndicatorToIndex(3)
                }
            }
        } catch (_: Exception) {}
    }

    private fun animateTabIndicatorToIndex(index: Int) {
        try {
            val container = findViewById<LinearLayout>(R.id.sectionTabs)
            val targetContainer = when (index) {
                0 -> findViewById<View>(R.id.tabProductContainer)
                1 -> findViewById<View>(R.id.tabReviewContainer)
                2 -> findViewById<View>(R.id.tabDetailContainer)
                3 -> findViewById<View>(R.id.tabRecommendContainer)
                else -> findViewById<View>(R.id.tabProductContainer)
            }
            // ensure layout measured
            container.post {
                try {
                    val indicatorWidth = (24 * resources.displayMetrics.density).toInt()
                    val targetLeft = targetContainer.left + (targetContainer.width - indicatorWidth) / 2
                    // 直接设置位置，不使用动画
                    tabIndicatorMover.translationX = targetLeft.toFloat()
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    private fun positionIndicatorImmediately(index: Int) {
        try {
            val container = findViewById<LinearLayout>(R.id.sectionTabs)
            container.post {
                try {
                    val indicatorWidth = (24 * resources.displayMetrics.density).toInt()
                    val targetContainer = when (index) {
                        0 -> findViewById<View>(R.id.tabProductContainer)
                        1 -> findViewById<View>(R.id.tabReviewContainer)
                        2 -> findViewById<View>(R.id.tabDetailContainer)
                        3 -> findViewById<View>(R.id.tabRecommendContainer)
                        else -> findViewById<View>(R.id.tabProductContainer)
                    }
                    val targetLeft = targetContainer.left + (targetContainer.width - indicatorWidth) / 2
                    tabIndicatorMover.translationX = targetLeft.toFloat()
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }

    private fun setActiveTabImmediate(index: Int) {
        try {
            // set all to inactive color first
            tabProduct.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
            tabReview.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
            tabDetail.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
            tabRecommend.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
            // animate indicator to target and set active text color immediately
            when (index) {
                0 -> {
                    tabProduct.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
                    // mark as user-initiated so scroll listener doesn't override immediately
                    try {
                        userInitiatedTabChange = true
                        clearUserInitiatedRunnable?.let { detailScrollView.removeCallbacks(it) }
                        clearUserInitiatedRunnable = Runnable { userInitiatedTabChange = false }
                        detailScrollView.postDelayed(clearUserInitiatedRunnable, 420)
                    } catch (_: Exception) {}
                    animateTabIndicatorToIndex(0)
                }
                1 -> {
                    tabReview.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
                    try {
                        userInitiatedTabChange = true
                        clearUserInitiatedRunnable?.let { detailScrollView.removeCallbacks(it) }
                        clearUserInitiatedRunnable = Runnable { userInitiatedTabChange = false }
                        detailScrollView.postDelayed(clearUserInitiatedRunnable, 420)
                    } catch (_: Exception) {}
                    animateTabIndicatorToIndex(1)
                }
                2 -> {
                    tabDetail.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
                    try {
                        userInitiatedTabChange = true
                        clearUserInitiatedRunnable?.let { detailScrollView.removeCallbacks(it) }
                        clearUserInitiatedRunnable = Runnable { userInitiatedTabChange = false }
                        detailScrollView.postDelayed(clearUserInitiatedRunnable, 420)
                    } catch (_: Exception) {}
                    animateTabIndicatorToIndex(2)
                }
                3 -> {
                    tabRecommend.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
                    try {
                        userInitiatedTabChange = true
                        clearUserInitiatedRunnable?.let { detailScrollView.removeCallbacks(it) }
                        clearUserInitiatedRunnable = Runnable { userInitiatedTabChange = false }
                        detailScrollView.postDelayed(clearUserInitiatedRunnable, 420)
                    } catch (_: Exception) {}
                    animateTabIndicatorToIndex(3)
                }
            }
        } catch (_: Exception) {}
    }

    private fun populateMockReviews() {
        try {
            reviewList.removeAllViews()
            
            // 调用真实API获取评价
            val call = api.getProductReviews(productId, 1, 2)
            call.enqueue(object : retrofit2.Callback<Map<String, Any>> {
                override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                    try {
                        if (response.isSuccessful) {
                            val body = response.body()
                            val data = body?.get("data") as? Map<String, Any>
                            val reviews = data?.get("reviews") as? List<Map<String, Any>>
                            val total = (data?.get("total") as? Number)?.toLong() ?: 0L
                            
                            // 更新评价数量标题
                            runOnUiThread {
                                reviewHeader.text = "商品评价($total)"
                            }
                            
                            reviews?.forEach { review ->
                                val nickname = review["nickname"] as? String ?: "匿名用户"
                                val content = review["content"] as? String ?: ""
                                val isRepeat = review["isRepeatCustomer"] as? Boolean ?: false
                                val avatar = review["avatar"] as? String
                                val rating = review["rating"] as? Int ?: 5
                                val createdAt = review["createdAt"] as? String ?: ""
                                
                                // 处理昵称（脱敏）
                                val maskedName = if (nickname.length > 2) {
                                    nickname[0] + "**" + nickname[nickname.length - 1]
                                } else {
                                    nickname
                                }
                                
                                runOnUiThread {
                                    val v = layoutInflater.inflate(R.layout.item_review, reviewList, false)
                                    val nameTv = v.findViewById<TextView>(R.id.reviewName)
                                    val tagTv = v.findViewById<TextView>(R.id.reviewTag)
                                    val textTv = v.findViewById<TextView>(R.id.reviewText)
                                    val avatarIv = v.findViewById<ImageView>(R.id.reviewAvatar)
                                    val ratingLayout = v.findViewById<LinearLayout>(R.id.ratingLayout)
                                    val reviewTimeTv = v.findViewById<TextView>(R.id.reviewTime)
                                    
                                    nameTv.text = maskedName
                                    textTv.text = content
                                    tagTv.visibility = if (isRepeat) View.VISIBLE else View.GONE
                                    
                                    // 设置星星评分
                                    val stars = listOf<ImageView>(
                                        ratingLayout.findViewById(R.id.star1),
                                        ratingLayout.findViewById(R.id.star2),
                                        ratingLayout.findViewById(R.id.star3),
                                        ratingLayout.findViewById(R.id.star4),
                                        ratingLayout.findViewById(R.id.star5)
                                    )
                                    stars.forEachIndexed { index, star ->
                                        star.setImageResource(if (index < rating) R.drawable.ic_star_filled else R.drawable.ic_star_empty)
                                    }
                                    
                                    // 设置评价时间
                                    if (createdAt.isNotEmpty()) {
                                        val formattedTime = try {
                                            val dateStr = createdAt.substring(0, 10)
                                            dateStr
                                        } catch (e: Exception) {
                                            createdAt
                                        }
                                        reviewTimeTv.text = formattedTime
                                    }
                                    
                                    // 加载头像
                                    if (!avatar.isNullOrEmpty()) {
                                        Glide.with(this@ProductDetailActivity)
                                            .load(avatar)
                                            .circleCrop()
                                            .placeholder(R.drawable.ic_default_avatar)
                                            .error(R.drawable.ic_default_avatar)
                                            .into(avatarIv)
                                    } else {
                                        avatarIv.setImageResource(R.drawable.ic_default_avatar)
                                    }
                                    
                                    reviewList.addView(v)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                
                override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                    t.printStackTrace()
                }
            })
            
            // 设置评价面板点击事件，跳转到评价列表页面
            reviewSection.setOnClickListener {
                val intent = Intent(this, ProductReviewsActivity::class.java)
                intent.putExtra("productId", productId)
                intent.putExtra("productTitle", currentProduct?.title)
                startActivity(intent)
            }
            
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun populateShopPanel() {

        try {
            val body = currentProduct
            if (body != null) {
                shopName.text = body.storeName ?: "店铺"
                // show description if available, else fallback to generic
                val desc = body.storeDescription ?: ""
                if (desc.isBlank()) {
                    shopDesc.visibility = View.GONE
                } else {
                    shopDesc.visibility = View.VISIBLE
                    shopDesc.text = desc
                }
                // load logo if present, show loading spinner while loading
                try {
                    val logo = body.storeLogoUrl ?: ""


                    if (logo.isNotBlank()) {
                        shopAvatarProgress.visibility = View.VISIBLE
                        shopAvatar.visibility = View.GONE
                        // use Glide directly to get callbacks
                        com.bumptech.glide.Glide.with(this)
                            .load(logo)
                            .apply(com.bumptech.glide.request.RequestOptions().circleCrop().placeholder(com.tiktok.android_app.R.drawable.default_user_photo).error(com.tiktok.android_app.R.drawable.default_user_photo))
                            .into(object : com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>() {
                                override fun onResourceReady(resource: android.graphics.drawable.Drawable, transition: com.bumptech.glide.request.transition.Transition<in android.graphics.drawable.Drawable>?) {
                                    shopAvatar.setImageDrawable(resource)
                                    shopAvatar.visibility = View.VISIBLE
                                    shopAvatarProgress.visibility = View.GONE
                                }
                                override fun onLoadCleared(placeholder: android.graphics.drawable.Drawable?) {
                                    shopAvatarProgress.visibility = View.GONE
                                }
                                override fun onLoadFailed(errorDrawable: android.graphics.drawable.Drawable?) {
                                    // keep spinner visible per requirement (show loading animation if logo not available)
                                    shopAvatar.visibility = View.GONE
                                    shopAvatarProgress.visibility = View.VISIBLE
                                }
                            })
                    } else {
                        // no logo provided -> keep showing loading spinner until logo appears
                        shopAvatar.visibility = View.GONE
                        shopAvatarProgress.visibility = View.VISIBLE
                    }
                } catch (_: Exception) {
                    try { shopAvatar.setImageResource(com.tiktok.android_app.R.drawable.default_user_photo) } catch (_: Exception) {}
                    shopAvatarProgress.visibility = View.GONE
                }
                // set up enter store button
                btnEnterStore.setOnClickListener {
                    val sid = body.storeId ?: 0L
                    if (sid != 0L) {
                        try {
                            val intent = Intent(this@ProductDetailActivity, StoreActivity::class.java)
                            intent.putExtra("storeId", sid)
                            intent.putExtra("storeName", body.storeName ?: "")
                            intent.putExtra("storeLogoUrl", body.storeLogoUrl ?: "")
                            intent.putExtra("storeDescription", body.storeDescription ?: "")
                            startActivity(intent)
                        } catch (_: Exception) {}
                    } else {
                        UnifiedToast.showInfo(this@ProductDetailActivity, "店铺信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    }
                }
                // set up view all recommend click - jump to store home page
                viewAllRecommendContainer.setOnClickListener {
                    val sid = body.storeId ?: 0L
                    if (sid != 0L) {
                        try {
                            val intent = Intent(this@ProductDetailActivity, StoreActivity::class.java)
                            intent.putExtra("storeId", sid)
                            intent.putExtra("storeName", body.storeName ?: "")
                            intent.putExtra("storeLogoUrl", body.storeLogoUrl ?: "")
                            intent.putExtra("storeDescription", body.storeDescription ?: "")
                            intent.putExtra("openHome", true)
                            startActivity(intent)
                        } catch (_: Exception) {}
                    } else {
                        UnifiedToast.showInfo(this@ProductDetailActivity, "店铺信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    }
                }
                // set up view all store category click - jump to store category page
                viewAllStoreCategoryContainer.setOnClickListener {
                    val sid = body.storeId ?: 0L
                    if (sid != 0L) {
                        try {
                            val intent = Intent(this@ProductDetailActivity, StoreActivity::class.java)
                            intent.putExtra("storeId", sid)
                            intent.putExtra("storeName", body.storeName ?: "")
                            intent.putExtra("storeLogoUrl", body.storeLogoUrl ?: "")
                            intent.putExtra("storeDescription", body.storeDescription ?: "")
                            intent.putExtra("openCategory", true)
                            // pass current product's category info to auto-select
                            body.categoryId?.let { cid ->
                                intent.putExtra("categoryId", cid)
                            }
                            body.categoryType?.let { ctype ->
                                intent.putExtra("categoryType", ctype)
                            }
                            startActivity(intent)
                        } catch (_: Exception) {}
                    } else {
                        UnifiedToast.showInfo(this@ProductDetailActivity, "店铺信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    }
                }
                if (!hideShopPanel) {
                    shopPanel.visibility = View.VISIBLE
                } else {
                    shopPanel.visibility = View.GONE
                }
            } else {
                shopName.text = "店铺"
                shopDesc.visibility = View.GONE
                try { shopAvatar.setImageResource(com.tiktok.android_app.R.drawable.enter_store_product_detail) } catch (_: Exception) {}
                shopPanel.visibility = View.GONE
            }
        } catch (e: Exception) {}
    }

    private fun populateStoreRecommendations(body: ProductDetailResponse?) {
        try {
            val storeId = body?.storeId
            val categoryId = body?.categoryId
            val categoryType = body?.categoryType

            // 如果没有店铺ID，隐藏整个店铺推荐区域
            if (storeId == null) {
                findViewById<View>(R.id.storeRecommendSection)?.visibility = View.GONE
                return
            }

            // query backend for products from the same store and category (exclude current product)
            api.getProducts(page = 1, pageSize = 10, categoryId = categoryId, categoryType = categoryType, storeId = storeId, isActive = true, storeActiveOnly = true)
                .enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                    override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                        try {
                            val respBody = response.body()
                            val productList = respBody?.data?.products ?: emptyList()
                            val list = mutableListOf<RecommendItem>()
                            val currentId = body.id

                            for (p in productList) {
                                try {
                                    val pid = p.id
                                    if (pid == currentId) continue
                                    val title = p.title ?: ""
                                    // 计算显示价格：优先显示SKU价格，否则显示基础价格
                                    val displayPrice = if (!p.skus.isNullOrEmpty()) {
                                        p.skus[0].price
                                    } else {
                                        p.basePrice ?: ""
                                    }
                                    val img = p.coverImage ?: p.images?.firstOrNull() ?: ""
                                    list.add(RecommendItem(pid, title, displayPrice, img))
                                    if (list.size >= 3) break
                                } catch (_: Exception) {}
                            }

                            // 根据是否有商品来显示列表或空状态
                            runOnUiThread {
                                if (list.isNotEmpty()) {
                                    storeRecommendRv.visibility = View.VISIBLE
                                    storeRecommendEmptyView.visibility = View.GONE
                                    (storeRecommendRv.adapter as? StoreRecommendAdapter)?.updateItems(list)
                                } else {
                                    storeRecommendRv.visibility = View.GONE
                                    storeRecommendEmptyView.visibility = View.VISIBLE
                                }
                            }
                        } catch (e: Exception) {
                            runOnUiThread {
                                storeRecommendRv.visibility = View.GONE
                                storeRecommendEmptyView.visibility = View.VISIBLE
                            }
                        }
                    }

                    override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {
                        runOnUiThread {
                            storeRecommendRv.visibility = View.GONE
                            storeRecommendEmptyView.visibility = View.VISIBLE
                        }
                    }
                })
        } catch (e: Exception) {
            // 出现异常时隐藏店铺推荐区域
            findViewById<View>(R.id.storeRecommendSection)?.visibility = View.GONE
        }
    }

    // loadRecommendByCategory 已移除（'你可能还喜欢' 面板被删除）

    data class RecommendItem(val id: Long, val title: String, val price: String, val imageUrl: String?)

    private inner class StoreRecommendAdapter(private var items: List<RecommendItem>) : RecyclerView.Adapter<StoreRecommendAdapter.VH>() {
        inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val img: ImageView = itemView.findViewById(R.id.itemRecoImage)
            val title: TextView = itemView.findViewById(R.id.itemRecoTitle)
            val price: TextView = itemView.findViewById(R.id.itemRecoPrice)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_store_recommend, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val recommend = items[position]
            holder.title.text = recommend.title
            holder.price.text = recommend.price
            if (!recommend.imageUrl.isNullOrBlank()) {
                try {
                    ImageLoader.loadImage(holder.img.context, recommend.imageUrl, holder.img)
                } catch (_: Exception) {
                    holder.img.setImageResource(com.tiktok.android_app.R.drawable.goods)
                }
            } else {
                holder.img.setImageResource(com.tiktok.android_app.R.drawable.goods)
            }
            holder.itemView.setOnClickListener {
                try {
                    if (recommend.id > 0L) {
                        val intent = Intent(this@ProductDetailActivity, ProductDetailActivity::class.java)
                        intent.putExtra("productId", recommend.id)
                        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                        this@ProductDetailActivity.startActivity(intent)
                    } else {
                        // invalid id - ignore and log for diagnostics
                        android.util.Log.w("ProductDetail", "Recommend click ignored invalid id=${recommend.id} title=${recommend.title}")
                        com.tiktok.android_app.utils.UnifiedToast.showInfo(this@ProductDetailActivity, "商品信息不可用", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    }
                } catch (e: Exception) {
                    // 静默处理错误
                }
            }
        }

        fun updateItems(newItems: List<RecommendItem>) {
            // ensure uniqueness by id when replacing items
            this.items = newItems.distinctBy { it.id }
            notifyDataSetChanged()
            try { this@ProductDetailActivity.runOnUiThread { updateRecommendEmptyState() } } catch (_: Exception) {}
        }
        fun appendItems(newItems: List<RecommendItem>) {
            if (newItems.isEmpty()) return
            // filter out items already present (by id) to avoid duplicates across pages
            val existingIds = this.items.map { it.id }.toSet()
            val filtered = newItems.filter { it.id !in existingIds }
            if (filtered.isEmpty()) return
            val combined = ArrayList<RecommendItem>(this.items.size + filtered.size)
            combined.addAll(this.items)
            combined.addAll(filtered)
            this.items = combined
            notifyDataSetChanged()
            try { this@ProductDetailActivity.runOnUiThread { updateRecommendEmptyState() } } catch (_: Exception) {}
        }
    }

    private inner class ProductRecommendGridAdapter(private var items: List<RecommendItem>) : RecyclerView.Adapter<ProductRecommendGridAdapter.VH>() {
        inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val img: ImageView = itemView.findViewById(R.id.itemRecoImage)
            val title: TextView = itemView.findViewById(R.id.itemRecoTitle)
            val price: TextView = itemView.findViewById(R.id.itemRecoPrice)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_recommend_grid, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val recommend = items[position]
            holder.title.text = recommend.title
            holder.price.text = recommend.price
            if (!recommend.imageUrl.isNullOrBlank()) {
                try {
                    ImageLoader.loadImage(holder.img.context, recommend.imageUrl, holder.img)
                } catch (_: Exception) {
                    holder.img.setImageResource(com.tiktok.android_app.R.drawable.goods)
                }
            } else {
                holder.img.setImageResource(com.tiktok.android_app.R.drawable.goods)
            }
            holder.itemView.setOnClickListener {
                try {
                    if (recommend.id > 0) {
                        val intent = Intent(this@ProductDetailActivity, ProductDetailActivity::class.java)
                        intent.putExtra("productId", recommend.id)
                        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                        this@ProductDetailActivity.startActivity(intent)
                    }
                } catch (e: Exception) {
                    // 静默处理错误
                }
            }
        }

        fun updateItems(newItems: List<RecommendItem>) {
            this.items = newItems
            notifyDataSetChanged()
            try { this@ProductDetailActivity.runOnUiThread { updateRecommendEmptyState() } } catch (_: Exception) {}
        }
        fun appendItems(newItems: List<RecommendItem>) {
            if (newItems.isEmpty()) return
            val combined = ArrayList<RecommendItem>(this.items.size + newItems.size)
            combined.addAll(this.items)
            combined.addAll(newItems)
            this.items = combined
            notifyDataSetChanged()
            try { this@ProductDetailActivity.runOnUiThread { updateRecommendEmptyState() } } catch (_: Exception) {}
        }
    }

    private fun populateRecommendGrid(body: ProductDetailResponse?) {
        try {
            // reset paging
            recommendPage = 1
            recommendHasMore = true
            (recommendGridRv.adapter as? ProductRecommendGridAdapter)?.updateItems(emptyList())
            // show loading animation for initial load
            recommendLoadingBar.visibility = View.VISIBLE
            loadRecommendPage()
        } catch (e: Exception) {
            // hide loading animation on error
            recommendLoadingBar.visibility = View.GONE
        }
    }

    private fun updateRecommendEmptyState() {
        try {
            val emptyView = findViewById<TextView>(R.id.recommendEmpty)
            val noMoreView = findViewById<TextView>(R.id.recommendNoMore)
            val rv = findViewById<RecyclerView>(R.id.recommendGridRv)
            val adapter = rv.adapter as? ProductRecommendGridAdapter
            val count = adapter?.itemCount ?: 0
            if (count == 0) {
                emptyView.visibility = View.VISIBLE
                rv.visibility = View.GONE
            } else {
                emptyView.visibility = View.GONE
                rv.visibility = View.VISIBLE
                // show no-more footer if no more pages available
                try {
                    if (!recommendHasMore) {
                        noMoreView.visibility = View.VISIBLE
                    } else {
                        noMoreView.visibility = View.GONE
                    }
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {}
    }

    private fun loadRecommendPage() {
        if (recommendLoading || !recommendHasMore) {
            // if loading was cancelled, hide loading animation
            recommendLoadingBar.visibility = View.GONE
            return
        }
        val body = currentProduct
        if (body == null) {
            recommendLoadingBar.visibility = View.GONE
            return
        }
        val cid = body.categoryId
        var ctype = body.categoryType
        if (cid == null) {
            // no category -> nothing to load
            recommendHasMore = false
            recommendLoadingBar.visibility = View.GONE
            return
        }
        recommendLoading = true
        // loading animation is already shown by the caller
        // If categoryType is not present, try to detect whether this is a store (custom) category or system category,
        // then call getProducts with the detected categoryType.
        fun callProductsWithType(detectedType: String?) {
            try {
                api.getRelatedProducts(body.id, page = recommendPage, pageSize = recommendPageSize)
                    .enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                        override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                            try {
                                val respBody = response.body()
                                val productList = respBody?.data?.products ?: emptyList<com.tiktok.android_app.model.MallProduct>()
                                val backendHasNext = respBody?.data?.hasNextPage ?: false
                                val currentIdLocal = body.id
                                val newOnes = productList.filter { it.id != currentIdLocal }
                                val items = newOnes.map { p ->
                                    val title = p.title ?: ""
                                    // 计算显示价格：优先显示SKU价格，否则显示基础价格
                                    val displayPrice = if (!p.skus.isNullOrEmpty()) {
                                        p.skus[0].price
                                    } else {
                                        p.basePrice ?: ""
                                    }
                                    val img = p.coverImage ?: p.images?.firstOrNull() ?: ""
                                    RecommendItem(p.id, title, displayPrice, img)
                                }.distinctBy { it.id }.take(recommendPageSize)

                                runOnUiThread {
                                    val adapter = (recommendGridRv.adapter as? ProductRecommendGridAdapter)
                                    if (items.isNotEmpty()) {
                                        if (adapter != null && adapter.itemCount > 0) {
                                            android.util.Log.d("Recommend", "Appending ${items.size} items from related endpoint")
                                            adapter.appendItems(items)
                                        } else {
                                            android.util.Log.d("Recommend", "Setting ${items.size} items as initial recommendation from related endpoint")
                                            adapter?.updateItems(items)
                                        }
                                        recommendGridRv.post { recommendGridRv.requestLayout() }
                                    } else {
                                        android.util.Log.d("Recommend", "Related endpoint returned no new items for productId=${body.id}")
                                    }
                                }

                                // 分页加载：根据后端返回判断是否还有更多数据
                                recommendLoading = false
                                recommendHasMore = backendHasNext && items.isNotEmpty()
                                // 只有还有更多数据时才递增页码
                                if (recommendHasMore) {
                                    recommendPage++
                                    android.util.Log.d("Recommend", "Page loaded, moving to page $recommendPage, hasMore=$recommendHasMore")
                                } else {
                                    android.util.Log.d("Recommend", "No more pages, stopping at page $recommendPage")
                                }
                                recommendLoadingBar.visibility = View.GONE
                                // 更新空状态和"暂无更多商品"的显示
                                updateRecommendEmptyState()
                            } catch (e: Exception) {
                                recommendLoading = false
                                recommendLoadingBar.visibility = View.GONE
                                updateRecommendEmptyState()
                            }
                        }
                        override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {
                            recommendLoading = false
                            recommendLoadingBar.visibility = View.GONE
                            // 没有更多数据了
                            recommendHasMore = false
                            updateRecommendEmptyState()
                        }
                    })
            } catch (e: Exception) {
                recommendLoading = false
                recommendLoadingBar.visibility = View.GONE
            }
        }

        if (ctype.isNullOrBlank()) {
            // detect type by checking store categories first (if storeId present), then system categories
            detectCategoryType(body) { detected ->
                android.util.Log.d("Recommend", "detectCategoryType result: $detected for cid=$cid")
                ctype = detected
                callProductsWithType(ctype)
            }
        } else {
            android.util.Log.d("Recommend", "categoryType already present: $ctype for cid=$cid")
            callProductsWithType(ctype)
        }
    }

    private fun detectCategoryType(body: ProductDetailResponse, callback: (String?) -> Unit) {
        try {
            val cid = body.categoryId ?: run { callback(null); return }
            val storeId = body.storeId
            // helper to robustly parse IDs that may be Number (Double/Int) or String ("1" or "1.0")
            fun parseIdAnyLocal(v: Any?): Long? {
                return try {
                    when (v) {
                        is Number -> v.toLong()
                        is String -> {
                            val s = v.trim()
                            s.toLongOrNull() ?: s.toDoubleOrNull()?.toLong()
                        }
                        else -> null
                    }
                } catch (_: Exception) { null }
            }
            if (storeId != null) {
                api.getCategoriesByStore(storeId).enqueue(object : retrofit2.Callback<Map<String, Any>> {
                    override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                        try {
                            val data = response.body()?.get("data") as? List<*>
                            // use outer parseIdAnyLocal
                            val match = data?.firstOrNull { item ->
                                val m = item as? Map<*, *>
                                val candidate = parseIdAnyLocal(m?.get("categoryId") ?: m?.get("id"))
                                candidate == cid
                            } as? Map<*, *>
                            if (match != null) {
                                callback("store")
                                return
                            }
                        } catch (_: Exception) {}
                        // fallback to system categories
                        api.getMallSystemCategories().enqueue(object : retrofit2.Callback<Map<String, Any>> {
                            override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                                try {
                                    val data = response.body()?.get("data") as? List<*>
                                    val match = data?.firstOrNull { item ->
                                        val m = item as? Map<*, *>
                                        val candidate = parseIdAnyLocal(m?.get("categoryId") ?: m?.get("id"))
                                        candidate == cid
                                    } as? Map<*, *>
                                    if (match != null) {
                                        callback("admin")
                                        return
                                    }
                                } catch (_: Exception) {}
                                callback(null)
                            }
                            override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                                callback(null)
                            }
                        })
                    }
                    override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                        // try system categories
                        api.getMallSystemCategories().enqueue(object : retrofit2.Callback<Map<String, Any>> {
                            override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                                try {
                                    val data = response.body()?.get("data") as? List<*>
                                    val match = data?.firstOrNull { item ->
                                        val m = item as? Map<*, *>
                                        val candidate = parseIdAnyLocal(m?.get("categoryId") ?: m?.get("id"))
                                        candidate == cid
                                    } as? Map<*, *>
                                    if (match != null) {
                                        callback("admin")
                                        return
                                    }
                                } catch (_: Exception) {}
                                callback(null)
                            }
                            override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                                callback(null)
                            }
                        })
                    }
                })
            } else {
                // only system categories possible
                api.getMallSystemCategories().enqueue(object : retrofit2.Callback<Map<String, Any>> {
                    override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                        try {
                            val data = response.body()?.get("data") as? List<*>
                            val match = data?.firstOrNull { item ->
                                ((item as? Map<*, *>)?.get("id")?.toString() == cid.toString())
                            } as? Map<*, *>
                            if (match != null) {
                                callback("admin")
                                return
                            }
                        } catch (_: Exception) {}
                        callback(null)
                    }
                    override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                        callback(null)
                    }
                })
            }
        } catch (e: Exception) {
            callback(null)
        }
    }

    private fun buildSkuViews(skus: List<com.tiktok.android_app.network.ProductSkuDto>) {
        // The SKU selection UI no longer displays inline pill chips.
        // Keep behavior simple: auto-select first SKU if available and update the selection text.
        if (skus.isNotEmpty()) {
            // use the same update helper to ensure prices reflect chosen SKU
            updateSelectionWithSku(skus[0].id, formatSkuLabel(skus[0]))
        } else {
            try { skuSelectionText.text = "请选择规格" } catch (_: Exception) {}
        }
    }

    private fun showSkuBottomSheet(skus: List<com.tiktok.android_app.network.ProductSkuDto>) {
        // allow empty skus: create a synthetic default SKU entry so the sheet always opens and shows current default spec
        val effectiveSkus: List<com.tiktok.android_app.network.ProductSkuDto>
        val isSyntheticDefault: Boolean
        if (skus.isEmpty()) {
            val basePrice = currentProduct?.basePrice ?: "0"
            effectiveSkus = listOf(com.tiktok.android_app.network.ProductSkuDto(0L, null, null, basePrice, null))
            isSyntheticDefault = true
        } else {
            effectiveSkus = skus
            isSyntheticDefault = false
        }
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.layout_sku_bottom_sheet, null)

        val img = view.findViewById<ImageView>(R.id.skuSheetImage)
        val specTv = view.findViewById<TextView>(R.id.skuSheetSelectedSpec)
        val priceTv = view.findViewById<TextView>(R.id.skuSheetPrice)
        val qtyMinus = view.findViewById<Button>(R.id.skuQtyMinus)
        val qtyText = view.findViewById<EditText>(R.id.skuQtyText)
        val qtyPlus = view.findViewById<Button>(R.id.skuQtyPlus)
        val qtyMaxLabel = view.findViewById<TextView>(R.id.skuQtyMaxLabel)
        val rv = view.findViewById<RecyclerView>(R.id.skuList)
        val addBtn = view.findViewById<Button>(R.id.skuSheetAddBtn)

        // load main image if available
        val firstImage = extractFirstImageUrl(currentProduct?.images)
        if (!firstImage.isNullOrBlank()) {
            try { ImageLoader.loadImage(this, firstImage, img) } catch (_: Exception) { img.setImageResource(com.tiktok.android_app.R.drawable.goods) }
        } else {
            img.setImageResource(com.tiktok.android_app.R.drawable.goods)
        }

        var currentSelectedSkuId = selectedSkuId.takeIf { it != 0L } ?: effectiveSkus.first().id
        var currentQty = 1
        fun refreshHeaderForSku(skuId: Long) {
            val sku = effectiveSkus.firstOrNull { it.id == skuId }
            val label = sku?.let { formatSkuLabel(it) } ?: "-"
            specTv.text = "已选：$label"
            priceTv.text = "¥${sku?.price ?: currentProduct?.basePrice}"
        }

        refreshHeaderForSku(currentSelectedSkuId)

        // Recycler adapter with selection highlight
        rv.layoutManager = LinearLayoutManager(this)
        val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
                val attrsTv: TextView = itemView.findViewById(R.id.skuAttrs)
                val priceTv: TextView = itemView.findViewById(R.id.skuPrice)
            }
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val v = LayoutInflater.from(parent.context).inflate(R.layout.item_sku_option, parent, false)
                return VH(v)
            }
            override fun getItemCount(): Int = effectiveSkus.size
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val vh = holder as VH
                val sku = effectiveSkus[position]
                val label = try { formatSkuLabel(sku) } catch (_: Exception) { sku.skuCode ?: "规格" }
                vh.attrsTv.text = label
                vh.priceTv.text = "¥${sku.price}"
                // highlight selected
                if (sku.id == currentSelectedSkuId) {
                    vh.itemView.setBackgroundResource(com.tiktok.android_app.R.drawable.bg_sku_option_selected)
                } else {
                    vh.itemView.setBackgroundResource(com.tiktok.android_app.R.drawable.bg_sku_option_default)
                }
                vh.itemView.setOnClickListener {
                    currentSelectedSkuId = sku.id
                    refreshHeaderForSku(currentSelectedSkuId)
                    notifyDataSetChanged()
                }
            }
        }
        rv.adapter = adapter

        // make qty editable with numeric keyboard and robust validation
        try {
            qtyText.setText(currentQty.toString())
            // initial label visibility
            try { qtyMaxLabel.visibility = if (currentQty >= 9999) View.VISIBLE else View.GONE } catch (_: Exception) {}
            var internalTextChange = false
            qtyText.setOnClickListener {
                try {
                    qtyText.requestFocus()
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showSoftInput(qtyText, InputMethodManager.SHOW_IMPLICIT)
                } catch (_: Exception) {}
            }
            qtyText.setOnEditorActionListener { _, _, _ ->
                try {
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.hideSoftInputFromWindow(qtyText.windowToken, 0)
                } catch (_: Exception) {}
                false
            }
            qtyText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                    if (internalTextChange) return
                    try {
                        val str = s?.toString()?.trim() ?: ""
                        // if user input length exceeds 4 digits, auto-adjust to max 9999
                        if (str.length > 4) {
                            internalTextChange = true
                            qtyText.setText("9999")
                            qtyText.setSelection(qtyText.text.length)
                            currentQty = 9999
                            try { qtyMaxLabel.visibility = View.VISIBLE } catch (_: Exception) {}
                            internalTextChange = false
                        } else {
                            val parsed = str.toIntOrNull()
                            if (parsed == null || parsed <= 0) {
                                // invalid input -> reset to 1
                                internalTextChange = true
                                qtyText.setText("1")
                                qtyText.setSelection(qtyText.text.length)
                                currentQty = 1
                                try { qtyMaxLabel.visibility = View.GONE } catch (_: Exception) {}
                                internalTextChange = false
                            } else if (parsed > 9999) {
                                // cap to max (redundant with length check, but safe)
                                internalTextChange = true
                                qtyText.setText("9999")
                                qtyText.setSelection(qtyText.text.length)
                                currentQty = 9999
                                try { qtyMaxLabel.visibility = View.VISIBLE } catch (_: Exception) {}
                                internalTextChange = false
                            } else {
                                currentQty = parsed
                                try { qtyMaxLabel.visibility = View.GONE } catch (_: Exception) {}
                            }
                        }
                    } catch (e: Exception) {
                        internalTextChange = true
                        qtyText.setText("1")
                        qtyText.setSelection(qtyText.text.length)
                        currentQty = 1
                        internalTextChange = false
                    }
                }
            })
        } catch (_: Exception) {}

        qtyMinus.setOnClickListener {
            if (currentQty > 1) {
                currentQty -= 1
                qtyText.setText(currentQty.toString())
                qtyText.setSelection(qtyText.text.length)
                try { qtyMaxLabel.visibility = if (currentQty >= 9999) View.VISIBLE else View.GONE } catch (_: Exception) {}
            }
        }
        qtyPlus.setOnClickListener {
            if (currentQty < 9999) {
                currentQty += 1
                qtyText.setText(currentQty.toString())
                qtyText.setSelection(qtyText.text.length)
                try { qtyMaxLabel.visibility = View.GONE } catch (_: Exception) {}
            } else {
                // already at max; ensure displayed value is capped
                qtyText.setText("9999")
                qtyText.setSelection(qtyText.text.length)
                currentQty = 9999
                try { qtyMaxLabel.visibility = View.VISIBLE } catch (_: Exception) {}
            }
        }

        addBtn.setOnClickListener {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val userIdStr = prefs.getString("user_id", "") ?: ""
            val userId = userIdStr.toLongOrNull()
            if (userId == null || userId == 0L) {
                // 未登录，提示用户
                UnifiedToast.showCenter(this, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                dialog.dismiss()
                return@setOnClickListener
            }
            // perform add with chosen sku and qty
            if (currentSelectedSkuId == 0L) {
                // product-level add (no SKU) — pass productId so backend stores product-level cart item
                performAddCart(userId, 0L, currentQty, productId)
            } else {
                performAddCart(userId, currentSelectedSkuId, currentQty)
            }
            dialog.dismiss()
        }

        dialog.setContentView(view)
        (view.parent as? FrameLayout)?.let { parent ->
            parent.setBackgroundColor(resources.getColor(android.R.color.transparent))
        }
        // ensure bottom sheet container has rounded top corners
        try {
            dialog.setOnShowListener {
                try {
                    val bottomSheet = (it as? BottomSheetDialog)?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                    bottomSheet?.background = ContextCompat.getDrawable(this, R.drawable.bg_bottom_sheet_rounded)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        // clear focus from qty EditText when tapping outside it inside the bottom sheet
        try {
            view.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    try {
                        val loc = IntArray(2)
                        qtyText.getLocationOnScreen(loc)
                        val left = loc[0]
                        val top = loc[1]
                        val right = left + qtyText.width
                        val bottom = top + qtyText.height
                        val rawX = event.rawX.toInt()
                        val rawY = event.rawY.toInt()
                        if (!(rawX in left..right && rawY in top..bottom)) {
                            if (qtyText.isFocused) {
                                try {
                                    qtyText.clearFocus()
                                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                                    imm?.hideSoftInputFromWindow(qtyText.windowToken, 0)
                                } catch (_: Exception) {}
                            }
                        }
                    } catch (_: Exception) {}
                }
                false
            }
        } catch (_: Exception) {}
        dialog.show()
    }

    /**
     * 规格选择面板（立即购买版本）
     * 选择规格后直接跳转到结算页面
     */
    private fun showSkuBottomSheetForBuy(skus: List<com.tiktok.android_app.network.ProductSkuDto>) {
        // allow empty skus: create a synthetic default SKU entry so the sheet always opens and shows current default spec
        val effectiveSkus: List<com.tiktok.android_app.network.ProductSkuDto>
        val isSyntheticDefault: Boolean
        if (skus.isEmpty()) {
            val basePrice = currentProduct?.basePrice ?: "0"
            effectiveSkus = listOf(com.tiktok.android_app.network.ProductSkuDto(0L, null, null, basePrice, null))
            isSyntheticDefault = true
        } else {
            effectiveSkus = skus
            isSyntheticDefault = false
        }
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.layout_sku_bottom_sheet_buy, null)

        val img = view.findViewById<ImageView>(R.id.skuSheetImage)
        val specTv = view.findViewById<TextView>(R.id.skuSheetSelectedSpec)
        val priceTv = view.findViewById<TextView>(R.id.skuSheetPrice)
        val qtyMinus = view.findViewById<Button>(R.id.skuQtyMinus)
        val qtyText = view.findViewById<EditText>(R.id.skuQtyText)
        val qtyPlus = view.findViewById<Button>(R.id.skuQtyPlus)
        val qtyMaxLabel = view.findViewById<TextView>(R.id.skuQtyMaxLabel)
        val rv = view.findViewById<RecyclerView>(R.id.skuList)
        val buyBtn = view.findViewById<Button>(R.id.skuSheetBuyBtn)

        // load main image if available
        val firstImage = extractFirstImageUrl(currentProduct?.images)
        if (!firstImage.isNullOrBlank()) {
            try { ImageLoader.loadImage(this, firstImage, img) } catch (_: Exception) { img.setImageResource(com.tiktok.android_app.R.drawable.goods) }
        } else {
            img.setImageResource(com.tiktok.android_app.R.drawable.goods)
        }

        var currentSelectedSkuId = selectedSkuId.takeIf { it != 0L } ?: effectiveSkus.first().id
        var currentQty = 1

        fun refreshHeaderForSku(skuId: Long) {
            val sku = effectiveSkus.firstOrNull { it.id == skuId }
            val label = sku?.let { formatSkuLabel(it) } ?: "-"
            specTv.text = "已选：$label"
            priceTv.text = "¥${sku?.price ?: currentProduct?.basePrice}"
        }

        refreshHeaderForSku(currentSelectedSkuId)

        // Recycler adapter with selection highlight
        rv.layoutManager = LinearLayoutManager(this)
        val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            inner class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
                val attrsTv: TextView = itemView.findViewById(R.id.skuAttrs)
                val priceTv: TextView = itemView.findViewById(R.id.skuPrice)
            }
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val v = LayoutInflater.from(parent.context).inflate(R.layout.item_sku_option, parent, false)
                return VH(v)
            }
            override fun getItemCount(): Int = effectiveSkus.size
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val vh = holder as VH
                val sku = effectiveSkus[position]
                val label = try { formatSkuLabel(sku) } catch (_: Exception) { sku.skuCode ?: "规格" }
                vh.attrsTv.text = label
                vh.priceTv.text = "¥${sku.price}"
                // highlight selected
                if (sku.id == currentSelectedSkuId) {
                    vh.itemView.setBackgroundResource(com.tiktok.android_app.R.drawable.bg_sku_option_selected)
                } else {
                    vh.itemView.setBackgroundResource(com.tiktok.android_app.R.drawable.bg_sku_option_default)
                }
                vh.itemView.setOnClickListener {
                    currentSelectedSkuId = sku.id
                    refreshHeaderForSku(currentSelectedSkuId)
                    notifyDataSetChanged()
                }
            }
        }
        rv.adapter = adapter

        // make qty editable with numeric keyboard and robust validation
        try {
            qtyText.setText(currentQty.toString())
            // initial label visibility
            try { qtyMaxLabel.visibility = if (currentQty >= 9999) View.VISIBLE else View.GONE } catch (_: Exception) {}
            var internalTextChange = false
            qtyText.setOnClickListener {
                try {
                    qtyText.requestFocus()
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showSoftInput(qtyText, InputMethodManager.SHOW_IMPLICIT)
                } catch (_: Exception) {}
            }
            qtyText.setOnEditorActionListener { _, _, _ ->
                try {
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.hideSoftInputFromWindow(qtyText.windowToken, 0)
                } catch (_: Exception) {}
                false
            }
            qtyText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                    if (internalTextChange) return
                    try {
                        val str = s?.toString()?.trim() ?: ""
                        if (str.length > 4) {
                            internalTextChange = true
                            qtyText.setText("9999")
                            qtyText.setSelection(qtyText.text.length)
                            currentQty = 9999
                            try { qtyMaxLabel.visibility = View.VISIBLE } catch (_: Exception) {}
                            internalTextChange = false
                        } else {
                            val parsed = str.toIntOrNull()
                            if (parsed == null || parsed <= 0) {
                                internalTextChange = true
                                qtyText.setText("1")
                                qtyText.setSelection(qtyText.text.length)
                                currentQty = 1
                                try { qtyMaxLabel.visibility = View.GONE } catch (_: Exception) {}
                                internalTextChange = false
                            } else if (parsed > 9999) {
                                internalTextChange = true
                                qtyText.setText("9999")
                                qtyText.setSelection(qtyText.text.length)
                                currentQty = 9999
                                try { qtyMaxLabel.visibility = View.VISIBLE } catch (_: Exception) {}
                                internalTextChange = false
                            } else {
                                currentQty = parsed
                                try { qtyMaxLabel.visibility = View.GONE } catch (_: Exception) {}
                            }
                        }
                    } catch (e: Exception) {
                        internalTextChange = true
                        qtyText.setText("1")
                        qtyText.setSelection(qtyText.text.length)
                        currentQty = 1
                        internalTextChange = false
                    }
                }
            })
        } catch (_: Exception) {}

        qtyMinus.setOnClickListener {
            if (currentQty > 1) {
                currentQty -= 1
                qtyText.setText(currentQty.toString())
                qtyText.setSelection(qtyText.text.length)
                try { qtyMaxLabel.visibility = if (currentQty >= 9999) View.VISIBLE else View.GONE } catch (_: Exception) {}
            }
        }
        qtyPlus.setOnClickListener {
            if (currentQty < 9999) {
                currentQty += 1
                qtyText.setText(currentQty.toString())
                qtyText.setSelection(qtyText.text.length)
                try { qtyMaxLabel.visibility = View.GONE } catch (_: Exception) {}
            } else {
                qtyText.setText("9999")
                qtyText.setSelection(qtyText.text.length)
                currentQty = 9999
                try { qtyMaxLabel.visibility = View.VISIBLE } catch (_: Exception) {}
            }
        }

        buyBtn.setOnClickListener {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val userIdStr = prefs.getString("user_id", "") ?: ""
            val userId = userIdStr.toLongOrNull()
            if (userId == null || userId == 0L) {
                UnifiedToast.showCenter(this, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                dialog.dismiss()
                return@setOnClickListener
            }

            // 更新选中的 SKU
            selectedSkuId = currentSelectedSkuId

            // 更新页面上的规格显示
            val sku = effectiveSkus.firstOrNull { it.id == currentSelectedSkuId }
            val label = sku?.let { formatSkuLabel(it) } ?: ""
            try {
                skuSelectionText.text = if (label.isNotBlank()) "已选：$label" else "已选：规格"
            } catch (_: Exception) {}

            // 关闭对话框
            dialog.dismiss()

            // 先加入购物车，成功后再跳转到结算页面
            val productId = currentProduct?.id ?: 0L
            if (currentSelectedSkuId == 0L) {
                // 无规格商品
                performAddCartThenCheckout(userId, 0L, currentQty, productId)
            } else {
                // 有规格商品
                performAddCartThenCheckout(userId, currentSelectedSkuId, currentQty, null)
            }
        }

        dialog.setContentView(view)
        (view.parent as? FrameLayout)?.let { parent ->
            parent.setBackgroundColor(resources.getColor(android.R.color.transparent))
        }
        // ensure bottom sheet container has rounded top corners
        try {
            dialog.setOnShowListener {
                try {
                    val bottomSheet = (it as? BottomSheetDialog)?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                    bottomSheet?.background = ContextCompat.getDrawable(this, R.drawable.bg_bottom_sheet_rounded)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        // clear focus from qty EditText when tapping outside it inside the bottom sheet
        try {
            view.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    try {
                        val loc = IntArray(2)
                        qtyText.getLocationOnScreen(loc)
                        val left = loc[0]
                        val top = loc[1]
                        val right = left + qtyText.width
                        val bottom = top + qtyText.height
                        val rawX = event.rawX.toInt()
                        val rawY = event.rawY.toInt()
                        if (!(rawX in left..right && rawY in top..bottom)) {
                            if (qtyText.isFocused) {
                                try {
                                    qtyText.clearFocus()
                                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                                    imm?.hideSoftInputFromWindow(qtyText.windowToken, 0)
                                } catch (_: Exception) {}
                            }
                        }
                    } catch (_: Exception) {}
                }
                false
            }
        } catch (_: Exception) {}
        dialog.show()
    }

    private fun formatSkuLabel(sku: com.tiktok.android_app.network.ProductSkuDto): String {
        return try {
            // synthetic default SKU uses id == 0L; show "默认规格" for that sentinel
            if (sku.id == 0L) return "默认规格"
            val raw = sku.attrs
            if (raw.isNullOrBlank()) return sku.skuCode ?: "规格"
            var s = raw.trim()
            // strip surrounding quotes if stored as "\"大份\"" or "'大份'"
            if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
                if (s.length >= 2) s = s.substring(1, s.length - 1)
            }
            if (s.startsWith("{") && s.endsWith("}")) {
                try {
                    val jo = org.json.JSONObject(s)
                    val keys = jo.keys()
                    val parts = mutableListOf<String>()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = jo.optString(k)
                        parts.add("$k:$v")
                    }
                    return parts.joinToString(" ")
                } catch (e: Exception) {
                    return s
                }
            }
            s
        } catch (e: Exception) {
            sku.skuCode ?: "规格"
        }
    }

    private fun extractFirstImageUrl(images: List<Map<String, Any>>?): String? {
        if (images.isNullOrEmpty()) return null
        for (m in images) {
            try {
                val url = when {
                    m.containsKey("url") -> m["url"]?.toString()
                    m.containsKey("src") -> m["src"]?.toString()
                    m.containsKey("image") -> m["image"]?.toString()
                    else -> m.values.firstOrNull()?.toString()
                }
                if (!url.isNullOrBlank()) return url
            } catch (_: Exception) {}
        }
        return null
    }

    private fun updateSelectionWithSku(skuId: Long, label: String?) {
        currentProduct?.let { body ->
            val sku = body.skus?.firstOrNull { it.id == skuId }
            selectedSkuId = skuId
            try {
                skuSelectionText.text = if (!label.isNullOrBlank()) "已选：$label" else sku?.let { formatSkuLabel(it) } ?: "已选："
            } catch (_: Exception) {}

            if (sku != null) {
                val skuPrice = sku.price
                val skuMarket = sku.marketPrice
                val hasDiscount = !skuMarket.isNullOrBlank() && !skuPrice.isNullOrBlank() && skuMarket != skuPrice
                if (hasDiscount) {
                    priceTv.text = "¥${skuMarket}"
                    discountTv.text = "折扣价 ¥${skuPrice}"
                    discountTv.visibility = View.VISIBLE
                    buyPillPrice.text = "折扣价 ¥${skuPrice}"
                    // reflect in bottom product detail area
                    try { productDetailPriceTv.text = "价格：¥${skuPrice}" } catch (_: Exception) {}
                } else {
                    priceTv.text = "¥${skuPrice ?: body.basePrice}"
                    discountTv.visibility = View.GONE
                    buyPillPrice.text = "价格 ¥${skuPrice ?: body.basePrice}"
                    try { productDetailPriceTv.text = "价格：¥${skuPrice ?: body.basePrice}" } catch (_: Exception) {}
                }
                try { productDetailSpec.text = "当前规格：${label ?: formatSkuLabel(sku)}" } catch (_: Exception) {}
            } else {
                // fallback to product base price
                priceTv.text = "¥${body.basePrice}"
                discountTv.visibility = View.GONE
                buyPillPrice.text = "价格 ¥${body.basePrice}"
                try { productDetailPriceTv.text = "价格：¥${body.basePrice}" } catch (_: Exception) {}
            }
        } ?: run {
            // no product loaded yet, clear selection text
            try { skuSelectionText.text = "请选择规格" } catch (_: Exception) {}
        }
    }

    private inner class ImagePagerAdapter(private val urls: List<String>) : RecyclerView.Adapter<ImagePagerAdapter.ImageViewHolder>() {
        inner class ImageViewHolder(val imageView: ImageView) : RecyclerView.ViewHolder(imageView)
        override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): ImageViewHolder {
            val iv = ImageView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.MATCH_PARENT)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            return ImageViewHolder(iv)
        }

        override fun getItemCount(): Int = urls.size

        override fun onBindViewHolder(holder: ImageViewHolder, position: Int) {
            val url = urls[position]
            ImageLoader.loadImage(holder.imageView.context, url, holder.imageView)
            holder.imageView.setOnClickListener {
                // simple click: toggle UI or show full screen - placeholder
            }
        }
    }

    private fun setupIndicator(count: Int) {
        pagerIndicator.removeAllViews()
        for (i in 0 until count) {
            val dot = View(this).apply {
                val size = (6 * resources.displayMetrics.density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    leftMargin = (4 * resources.displayMetrics.density).toInt()
                    rightMargin = (4 * resources.displayMetrics.density).toInt()
                }
                setBackgroundResource(com.tiktok.android_app.R.drawable.bg_circle_gray)
            }
            pagerIndicator.addView(dot)
        }
        updateIndicator(0)
    }

    private fun updateIndicator(activeIndex: Int) {
        for (i in 0 until pagerIndicator.childCount) {
            val child = pagerIndicator.getChildAt(i)
            if (i == activeIndex) {
                child.setBackgroundResource(com.tiktok.android_app.R.drawable.bg_circle_active)
            } else {
                child.setBackgroundResource(com.tiktok.android_app.R.drawable.bg_circle_gray)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // 清理Handler，防止内存泄漏
        loadMoreHandler.removeCallbacks(loadMoreRunnable)
    }

    /**
     * 检查并显示新用户优惠券
     */
    private fun checkNewUserCoupon() {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = token?.let {
            try {
                JwtUtils.getUserIdFromToken(it)
            } catch (e: Exception) {
                0L
            }
        } ?: 0L

        if (userId <= 0) {
            couponSection.visibility = View.GONE
            return
        }

        val api = ApiClient.getCouponApi()
        api.getNewUserCoupon().enqueue(object : Callback<ApiResponse<Map<String, Any>>> {
            override fun onResponse(call: Call<ApiResponse<Map<String, Any>>>, response: Response<ApiResponse<Map<String, Any>>>) {
                if (response.isSuccessful) {
                    val apiResponse = response.body()
                    if (apiResponse?.code == 200) {
                        val data = apiResponse.data
                        val hasReceived = data?.get("hasReceived") as? Boolean ?: true
                        if (hasReceived) {
                            couponSection.visibility = View.GONE
                        } else {
                            couponSection.visibility = View.VISIBLE
                        }
                    } else {
                        couponSection.visibility = View.GONE
                    }
                } else {
                    couponSection.visibility = View.GONE
                }
            }

            override fun onFailure(call: Call<ApiResponse<Map<String, Any>>>, t: Throwable) {
                couponSection.visibility = View.GONE
            }
        })
    }

    /**
     * 领取新用户优惠券 - 显示弹窗
     */
    private fun claimNewUserCoupon() {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = token?.let {
            try {
                JwtUtils.getUserIdFromToken(it)
            } catch (e: Exception) {
                0L
            }
        } ?: 0L

        if (userId <= 0) {
            UnifiedToast.showInfo(this, "请先登录", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
            return
        }

        val api = ApiClient.getCouponApi()
        api.getNewUserCoupon().enqueue(object : Callback<ApiResponse<Map<String, Any>>> {
            override fun onResponse(call: Call<ApiResponse<Map<String, Any>>>, response: Response<ApiResponse<Map<String, Any>>>) {
                if (response.isSuccessful) {
                    val apiResponse = response.body()
                    if (apiResponse?.code == 200) {
                        val data = apiResponse.data
                        val coupon = data?.get("coupon") as? Map<*, *>
                        val hasReceived = data?.get("hasReceived") as? Boolean ?: true

                        if (hasReceived) {
                            UnifiedToast.showInfo(this@ProductDetailActivity, "您已领取过该优惠券", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                            couponSection.visibility = View.GONE
                            return
                        }

                        if (coupon != null) {
                            val couponId = (coupon["id"] as? Number)?.toLong()
                            if (couponId != null) {
                                pendingCouponId = couponId
                                showCouponPopup(coupon)
                            }
                        } else {
                            UnifiedToast.showInfo(this@ProductDetailActivity, "暂无可领取的优惠券", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        UnifiedToast.showError(this@ProductDetailActivity, apiResponse?.message ?: "获取优惠券信息失败")
                    }
                } else {
                    UnifiedToast.showError(this@ProductDetailActivity, "获取优惠券信息失败")
                }
            }

            override fun onFailure(call: Call<ApiResponse<Map<String, Any>>>, t: Throwable) {
                UnifiedToast.showError(this@ProductDetailActivity, "网络错误: ${t.message}")
            }
        })
    }

    /**
     * 显示新人优惠券弹窗
     */
    private fun showCouponPopup(coupon: Map<*, *>) {
        val inflater = LayoutInflater.from(this)
        couponPopupView = inflater.inflate(R.layout.popup_new_user_coupon, null)

        val rootView = couponPopupView as FrameLayout

        // 设置优惠券信息
        val tvCouponAmount = rootView.findViewById<TextView>(R.id.tvCouponAmount)
        val tvCouponName = rootView.findViewById<TextView>(R.id.tvCouponName)
        val tvCouponCondition = rootView.findViewById<TextView>(R.id.tvCouponCondition)
        val tvCouponExpire = rootView.findViewById<TextView>(R.id.tvCouponExpire)
        val btnClaimCoupon = rootView.findViewById<Button>(R.id.btnClaimCoupon)
        val btnClosePopup = rootView.findViewById<ImageView>(R.id.btnClosePopup)

        // 填充数据
        val discountValue = (coupon["discountValue"] as? Number)?.toDouble() ?: 24.0
        val thresholdAmount = (coupon["thresholdAmount"] as? Number)?.toDouble() ?: 0.0
        val couponName = coupon["name"] as? String ?: "新人专属优惠券"

        tvCouponAmount.text = discountValue.toInt().toString()
        tvCouponName.text = couponName

        if (thresholdAmount > 0) {
            tvCouponCondition.text = "满${thresholdAmount.toInt()}元可用"
        } else {
            tvCouponCondition.text = "无门槛使用"
        }

        // 有效期
        val isPermanent = coupon["isPermanent"] as? Boolean ?: false
        val expireAt = coupon["endTime"] as? String ?: coupon["expireAt"] as? String ?: ""
        val expireText = if (isPermanent) {
            "永久有效"
        } else {
            if (expireAt.contains("T")) {
                "有效期至：" + expireAt.substringBefore("T").replace("-", ".")
            } else {
                "有效期至：" + expireAt.replace("-", ".")
            }
        }
        tvCouponExpire.text = expireText

        // 领取按钮点击事件
        btnClaimCoupon.setOnClickListener {
            pendingCouponId?.let { couponId ->
                executeClaimCoupon(couponId)
            }
        }

        // 关闭按钮
        btnClosePopup.setOnClickListener {
            dismissCouponPopup()
        }

        // 点击遮罩关闭（点击外部遮罩区域）
        val maskView = rootView.findViewById<View>(R.id.maskView)
        maskView.setOnClickListener {
            dismissCouponPopup()
        }

        // 木制抽屉（直接显示在中间）
        val woodenDrawer = rootView.findViewById<LinearLayout>(R.id.woodenDrawer)
        woodenDrawer.setOnClickListener { /* 阻止事件穿透 */ }

        // 优惠券内容（从抽屉中向上滑出）
        val couponContent = rootView.findViewById<LinearLayout>(R.id.couponContent)

        // 添加到根视图
        val contentView = findViewById<android.view.ViewGroup>(android.R.id.content)
        contentView.addView(couponPopupView)

        // 遮罩淡入动画
        maskView.alpha = 0f
        maskView.animate()
            ?.alpha(1f)
            ?.setDuration(200)
            ?.start()

        // 抽屉弹入动画（缩放+透明度）
        woodenDrawer.scaleX = 0.8f
        woodenDrawer.scaleY = 0.8f
        woodenDrawer.alpha = 0f
        woodenDrawer.animate()
            ?.scaleX(1f)
            ?.scaleY(1f)
            ?.alpha(1f)
            ?.setDuration(250)
            ?.setInterpolator(DecelerateInterpolator())
            ?.withEndAction {
                // 抽屉出现后，优惠券内容从上方滑入
                couponContent.translationY = -2000f
                couponContent.animate()
                    ?.translationY(0f)
                    ?.setDuration(350)
                    ?.setInterpolator(DecelerateInterpolator(1.2f))
                    ?.start()
            }
            ?.start()
    }

    /**
     * 关闭优惠券弹窗
     */
    private fun dismissCouponPopup() {
        val rootView = couponPopupView ?: return
        val maskView = rootView.findViewById<View>(R.id.maskView)
        val woodenDrawer = rootView.findViewById<LinearLayout>(R.id.woodenDrawer)
        val couponContent = rootView.findViewById<LinearLayout>(R.id.couponContent)

        // 优惠券内容先滑出（向上）
        couponContent.animate()
            ?.translationY(-2000f)
            ?.setDuration(200)
            ?.setInterpolator(AccelerateInterpolator())
            ?.withEndAction {
                // 遮罩淡出
                maskView.animate()
                    ?.alpha(0f)
                    ?.setDuration(150)
                    ?.start()

                // 抽屉淡出
                woodenDrawer.animate()
                    ?.scaleX(0.8f)
                    ?.scaleY(0.8f)
                    ?.alpha(0f)
                    ?.setDuration(200)
                    ?.setInterpolator(AccelerateInterpolator())
                    ?.withEndAction {
                        val contentView = findViewById<android.view.ViewGroup>(android.R.id.content)
                        contentView.removeView(couponPopupView)
                        couponPopupView = null
                    }
                    ?.start()
            }
            ?.start()
    }

    /**
     * 执行领取优惠券
     */
    private fun executeClaimCoupon(couponId: Long) {
        val api = ApiClient.getCouponApi()
        val request = ClaimCouponRequest(couponId)
        api.claimCoupon(request).enqueue(object : Callback<ApiResponse<String>> {
            override fun onResponse(call: Call<ApiResponse<String>>, response: Response<ApiResponse<String>>) {
                if (response.isSuccessful) {
                    val apiResponse = response.body()
                    if (apiResponse?.code == 200) {
                        // 领取成功 - 关闭弹窗并隐藏优惠券入口
                        dismissCouponPopup()
                        couponSection.visibility = View.GONE
                        UnifiedToast.showSuccessCenter(this@ProductDetailActivity, "领取成功！", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    } else {
                        UnifiedToast.showInfo(this@ProductDetailActivity, apiResponse?.message ?: "领取失败", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
                    }
                } else {
                    UnifiedToast.showError(this@ProductDetailActivity, "领取失败: ${response.code()}")
                }
            }

            override fun onFailure(call: Call<ApiResponse<String>>, t: Throwable) {
                UnifiedToast.showError(this@ProductDetailActivity, "网络错误: ${t.message}")
            }
        })
    }
}

