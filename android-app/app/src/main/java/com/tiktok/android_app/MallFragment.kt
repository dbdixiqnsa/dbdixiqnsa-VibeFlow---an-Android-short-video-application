package com.tiktok.android_app

import com.bumptech.glide.Glide
import kotlin.math.abs
import kotlin.math.pow
import androidx.lifecycle.lifecycleScope
import com.tiktok.android_app.model.ProductPageResponse
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.JwtUtils
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.network.CategoryResponse
import com.tiktok.android_app.network.AdminCategoryResponse
import com.tiktok.android_app.network.AddCartRequest
import com.tiktok.android_app.network.CreateOrderRequest
import com.tiktok.android_app.network.CreateOrderItem
import com.tiktok.android_app.network.UpdateCartItemRequest
import com.tiktok.android_app.network.ProductSkuDto
import com.tiktok.android_app.network.ProductDetailResponse
import com.tiktok.android_app.adapter.MallAdapter
import com.tiktok.android_app.model.MallProduct
import com.tiktok.android_app.model.Category
import com.tiktok.android_app.CartActivity
import com.tiktok.android_app.AiChatActivity
import com.tiktok.android_app.LoginActivity
import com.tiktok.android_app.AddAddressActivity
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.AddressResponse
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.os.Bundle
import kotlin.math.abs
import kotlin.math.pow
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.GestureDetector
import android.widget.GridLayout
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.util.TypedValue
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import android.graphics.Typeface
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.graphics.Color
import android.view.WindowManager
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import org.json.JSONArray

class MallFragment : Fragment() {

    private lateinit var productRecycler: RecyclerView
    private lateinit var categoryLoadingOverlay: View
    private lateinit var otherCategoryScroll: android.widget.HorizontalScrollView
    private lateinit var otherCategoryContainer: android.widget.LinearLayout
    private lateinit var tabRecommend: TextView
    private lateinit var quickEntryContainer: android.widget.LinearLayout
    private lateinit var categoryRowContainer: android.widget.LinearLayout
    private lateinit var stickyCategoryContainer: FrameLayout
    private lateinit var categoryRowPlaceholder: android.widget.LinearLayout
    private lateinit var otherCategoryScrollPlaceholder: android.widget.HorizontalScrollView
    private lateinit var otherCategoryContainerPlaceholder: android.widget.LinearLayout
    private lateinit var tabRecommendPlaceholder: TextView
    private lateinit var contentContainer: FrameLayout
    private lateinit var nestedScrollView: NestedScrollView
    private lateinit var emptyStateContainer: LinearLayout
    private lateinit var emptyStateText: TextView
    private lateinit var initialLoadingContainer: LinearLayout
    private lateinit var searchInput: android.widget.EditText
    private lateinit var cartBadge: TextView
    private var addressDialog: BottomSheetDialog? = null
    private var addressRecyclerView: RecyclerView? = null
    private var isInitialLoad = true
    private var categorySticky = false
    private var quickEntryHeight = 0
    private var categoryHeight = 0

    // 分页相关变量
    private var currentPage = 1
    private val pageSize = 20
    private var isLoadingMore = false
    private var hasMorePages = true
    private var currentCategoryName = ""
    private var currentCategoryId: Long? = null
    private var currentCategoryType: String? = null
    private var allProducts = mutableListOf<MallProduct>()

    // 存储系统分类信息，用于点击时获取分类ID
    private var systemCategories = mutableListOf<AdminCategoryResponse>()

    // 重试机制相关变量
    private var isRetryLoadingCategories = false

    private lateinit var douyinTypeface: Typeface

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_mall, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        productRecycler = view.findViewById(R.id.mallRecyclerView)
        // skeleton screen removed; use categoryLoadingOverlay for category clicks
        categoryLoadingOverlay = view.findViewById(R.id.categoryLoadingOverlay)
        otherCategoryScroll = view.findViewById(R.id.otherCategoryScroll)
        otherCategoryContainer = view.findViewById(R.id.otherCategoryContainer)
        tabRecommend = view.findViewById(R.id.tab_recommend)
        // font applied via res/font (douyin_sans_bold) in XML/styles; no asset loading needed
        quickEntryContainer = view.findViewById(R.id.quickEntryContainer)
        categoryRowContainer = view.findViewById(R.id.categoryRowContainer)
        stickyCategoryContainer = view.findViewById(R.id.stickyCategoryContainer)
        categoryRowPlaceholder = view.findViewById(R.id.categoryRowPlaceholder)
        otherCategoryScrollPlaceholder = view.findViewById(R.id.otherCategoryScrollPlaceholder)
        otherCategoryContainerPlaceholder = view.findViewById(R.id.otherCategoryContainerPlaceholder)
        tabRecommendPlaceholder = view.findViewById(R.id.tab_recommend_placeholder)
        contentContainer = view.findViewById(R.id.contentContainer)
        nestedScrollView = view.findViewById(R.id.nestedScrollView)
        emptyStateContainer = view.findViewById(R.id.emptyStateContainer)
        emptyStateText = view.findViewById(R.id.emptyStateText)
        initialLoadingContainer = view.findViewById(R.id.initialLoadingContainer)

        val spanCount = 2
        val staggeredLayout = StaggeredGridLayoutManager(spanCount, StaggeredGridLayoutManager.VERTICAL)
        productRecycler.layoutManager = staggeredLayout
        // 关闭 RecyclerView 的嵌套滚动以便 NestedScrollView 正确处理整体滚动（同时避免测量问题）
        try {
            productRecycler.isNestedScrollingEnabled = false
            productRecycler.setHasFixedSize(false)
        } catch (e: Exception) {}

        // 添加无限滚动监听器
        productRecycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)

                // 检查是否滚动到最底部
                val layoutManager = recyclerView.layoutManager as? StaggeredGridLayoutManager ?: return
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val firstVisibleItemPositions = layoutManager.findFirstVisibleItemPositions(null)

                val firstVisibleItem = if (firstVisibleItemPositions.isNotEmpty()) {
                    firstVisibleItemPositions[0]
                } else {
                    0
                }

                // 当还有更多页面且没有正在加载时，检查是否需要加载更多
                if (hasMorePages && !isLoadingMore) {
                    // 计算是否接近底部（提前5个项目开始加载）
                    if (visibleItemCount + firstVisibleItem >= totalItemCount - 5) {
                        // 加载更多商品
                        loadProductsForCategory(currentCategoryName, isLoadMore = true)
                    }
                }
            }
        })

        val iconCart = view.findViewById<ImageView>(R.id.iconCart)
        val iconOrders = view.findViewById<ImageView>(R.id.iconOrders)
        searchInput = view.findViewById(R.id.searchInput)
        val btnSearch = view.findViewById<TextView>(R.id.btnSearch)
        val btnReset = view.findViewById<TextView>(R.id.btnReset)
        cartBadge = view.findViewById(R.id.cartBadge)

        iconCart.setOnClickListener {
            // 检查登录状态
            val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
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
                UnifiedToast.showCenter(requireContext(), "请先登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 已登录，跳转到购物车页面
            startActivity(Intent(requireContext(), CartActivity::class.java))
        }
        iconOrders.setOnClickListener {
            // 检查登录状态
            val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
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
                UnifiedToast.showCenter(requireContext(), "请先登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 已登录，跳转到订单列表页面
            startActivity(Intent(requireContext(), OrderListActivity::class.java))
        }

        // 设置搜索框的键盘搜索事件
        searchInput.setOnEditorActionListener { v, actionId, event ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                performSearch()
                true
            } else {
                false
            }
        }

        // 输入框文本变化监听器
        searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                // 根据输入框是否有内容来显示/隐藏重置按钮
                btnReset.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
        })

        // 重置按钮点击事件
        btnReset.setOnClickListener {
            searchInput.text.clear()
            // 清空后执行搜索，显示当前分类的所有商品
            loadProductsForCategory(currentCategoryName)
        }

        // 搜索按钮点击事件
        btnSearch.setOnClickListener {
            performSearch()
        }

        // 加载所有系统分类
        loadSystemCategories()

        // 初始化 tabs 点击与选中逻辑
        setupCategoryTabs(view)

        // 设置滚动监听，实现粘性分类区效果
        setupScrollBehavior()

        // 测量功能区和分类区高度
        measureHeights()

        // 设置功能区五个入口的点击事件
        setupQuickEntryClicks()

        // Toolbar should not apply status bar insets here because the Activity topNavigationBar
        // already accounts for the status bar. Keeping toolbar height as defined in XML
        // avoids extra spacing between the global top navigation and the search area.

        // 默认加载推荐（仅在非重试加载情况下）
        if (!isRetryLoadingCategories) {
            selectCategory(tabRecommend, "推荐")
        }
    }

    private fun openCamera() {
        try {
            val takePictureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            if (takePictureIntent.resolveActivity(requireActivity().packageManager) != null) {
                startActivityForResult(takePictureIntent, REQ_IMAGE_CAPTURE)
            } else {
                UnifiedToast.showErrorCenter(requireContext(), "未找到相机应用", ColorTheme.DARK_TRANSPARENT)
            }
        } catch (e: Exception) {
            UnifiedToast.showErrorCenter(requireContext(), "无法打开相机，请检查相机权限", ColorTheme.DARK_TRANSPARENT)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAMERA_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCamera()
            } else {
                UnifiedToast.showErrorCenter(requireContext(), "需要相机权限以打开相机", ColorTheme.DARK_TRANSPARENT)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Fragment 不负责修改 window 的状态栏外观，MainActivity 统一管理
        // 更新购物车红点
        updateCartBadge()
    }

    override fun onPause() {
        // 不恢复状态栏设置，让 MainActivity 负责页面间的状态栏切换
        super.onPause()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_IMAGE_CAPTURE && resultCode == Activity.RESULT_OK) {
            UnifiedToast.showSuccessCenter(requireContext(), "已拍摄图片（仅示例）", ColorTheme.DARK_TRANSPARENT)
        }
    }

    companion object {
        private const val REQ_CAMERA_PERMISSION = 1001
        private const val REQ_IMAGE_CAPTURE = 1002
    }
    
    private fun setupCategoryTabs(root: View) {
        // 首先复制分类项到占位符区域
        copyCategoryItemsToPlaceholder()

        // 收集所有标签（包括固定的推荐和可滑动容器内的项）
        val tabs = mutableListOf<TextView>()
        tabs.add(tabRecommend)

        // 遍历 otherCategoryContainer 的子项并设置点击监听
        for (i in 0 until otherCategoryContainer.childCount) {
            val child = otherCategoryContainer.getChildAt(i)
            if (child is TextView) {
                tabs.add(child)
                child.setOnClickListener { v ->
                    selectCategory(child, child.text.toString())
                }
            }
        }

        // 设置推荐点击（固定项）
        tabRecommend.setOnClickListener {
            selectCategory(tabRecommend, "推荐")
        }

        // 同时设置占位符区域的点击监听
        tabRecommendPlaceholder.setOnClickListener {
            selectCategory(tabRecommend, "推荐")
        }

        // 遍历占位符区域的子项并设置点击监听
        for (i in 0 until otherCategoryContainerPlaceholder.childCount) {
            val child = otherCategoryContainerPlaceholder.getChildAt(i)
            if (child is TextView) {
                child.setOnClickListener { v ->
                    selectCategory(child, child.text.toString())
                }
            }
        }
    }

    private fun copyCategoryItemsToPlaceholder() {
        // 清空占位符容器
        otherCategoryContainerPlaceholder.removeAllViews()

        // 复制推荐标签
        tabRecommendPlaceholder.text = tabRecommend.text
        tabRecommendPlaceholder.setTextColor(tabRecommend.textColors)
        // textSize/getTextSize use different units (px vs sp). Preserve exact pixel size.
        tabRecommendPlaceholder.setTextSize(TypedValue.COMPLEX_UNIT_PX, tabRecommend.textSize)

        // 复制其他分类项
        for (i in 0 until otherCategoryContainer.childCount) {
            val originalChild = otherCategoryContainer.getChildAt(i)
            if (originalChild is TextView) {
                val placeholderChild = TextView(requireContext()).apply {
                    text = originalChild.text
                    setTextColor(originalChild.textColors)
                    // 保持与原始控件一样的像素大小
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, originalChild.textSize)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.MATCH_PARENT
                    ).apply {
                        gravity = android.view.Gravity.CENTER
                        setPadding(
                            originalChild.paddingLeft,
                            originalChild.paddingTop,
                            originalChild.paddingRight,
                            originalChild.paddingBottom
                        )
                    }
                    gravity = android.view.Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                }
                // copy tag (category id) if exists so placeholder clicks can use id-based lookup
                try { placeholderChild.tag = originalChild.tag } catch (_: Exception) {}
                otherCategoryContainerPlaceholder.addView(placeholderChild)
            }
        }
    }

    /**
     * 从服务器获取所有系统分类并填充到UI中
     */
    private fun loadSystemCategories() {
        try {

            // 显示加载状态
            showCategoryLoading()

            // 清除当前的分类选择状态，避免重新加载时自动触发商品加载
            currentCategoryId = null
            currentCategoryType = null
            currentCategoryName = ""

            val mallApi = ApiClient.createService(MallApi::class.java)
            val call = mallApi.getSystemCategories() // 获取所有系统分类

            call.enqueue(object : Callback<ApiResponse<List<AdminCategoryResponse>>> {
                override fun onResponse(
                    call: Call<ApiResponse<List<AdminCategoryResponse>>>,
                    response: Response<ApiResponse<List<AdminCategoryResponse>>>
                ) {
                    try {
                        if (response.isSuccessful) {
                            val apiResponse = response.body()
                            if (apiResponse?.code == 200 && apiResponse.data != null) {
                                val categories = apiResponse.data
                                if (categories.isNotEmpty()) {
                                    // 存储完整的分类信息
                                    systemCategories.clear()
                                    systemCategories.addAll(categories)
                                // 只显示分类名称（保留 id 信息以便点击时使用）
                                    populateCategories(categories)
                                    // 重置重试加载标志位
                                    isRetryLoadingCategories = false
                                } else {
                                    // 没有分类数据，显示空状态
                                    showEmptyCategories()
                                    // 重置重试加载标志位
                                    isRetryLoadingCategories = false
                                }
                            } else {
                                // API返回错误，自动重试加载
                                retryLoadCategoriesWithDelay()
                            }
                        } else {
                            // 网络请求失败，自动重试加载
                            retryLoadCategoriesWithDelay()
                        }
                    } catch (e: Exception) {
                        retryLoadCategoriesWithDelay()
                    } finally {
                        hideCategoryLoading()
                    }
                }

                override fun onFailure(call: Call<ApiResponse<List<AdminCategoryResponse>>>, t: Throwable) {
                    try {
                        // 不隐藏加载状态，保持加载动画显示
                        retryLoadCategoriesWithDelay()
                    } catch (e: Exception) {
                        // 如果重试失败，至少隐藏加载状态
                        hideCategoryLoading()
                    }
                }
            })
        } catch (e: Exception) {
            retryLoadCategoriesWithDelay()
        }
    }

    /**
     * 显示空分类状态
     */
    private fun showEmptyCategories() {
        try {
            // 清空原始容器
            otherCategoryContainer.removeAllViews()

            val grayColor = ContextCompat.getColor(requireContext(), R.color.gray_light)
            val pad = (8 * resources.displayMetrics.density).toInt()  // 减少间距从12dp到8dp

            val tv = TextView(requireContext()).apply {
                text = "暂无分类"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(grayColor)
                try { typeface = douyinTypeface } catch (e: Exception) {}
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
                ).apply {
                    gravity = android.view.Gravity.CENTER
                    setPadding(pad, 0, (16 * resources.displayMetrics.density).toInt(), 0)  // 右侧增加16dp间距
                }
                gravity = android.view.Gravity.CENTER
                isClickable = false
                isFocusable = false
            }
            otherCategoryContainer.addView(tv)

            // 重新设置分类标签的点击监听
            setupCategoryTabs(requireView())
        } catch (e: Exception) {
            UnifiedToast.showErrorCenter(requireContext(), "显示失败，请重启应用", ColorTheme.DARK_TRANSPARENT)
        }
    }

    /**
     * 自动重试加载分类（不再显示错误状态，而是继续显示加载动画并自动重试）
     */
    private fun retryLoadCategoriesWithDelay(delayMillis: Long = 2000) {
        try {
            // 使用Handler延迟执行重试
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                // 检查Fragment是否仍然有效
                if (isAdded && !isDetached) {
                    loadSystemCategories()
                }
            }, delayMillis)
        } catch (e: Exception) {
            // 如果Handler失败，直接重试
            try {
                if (isAdded && !isDetached) {
                    loadSystemCategories()
                }
            } catch (e2: Exception) {
                // 忽略异常
            }
        }
    }

    /**
     * 将分类列表填充到UI中（接收完整 AdminCategoryResponse 列表）
     */
    private fun populateCategories(categories: List<com.tiktok.android_app.network.AdminCategoryResponse>) {
        try {
            // 清空原始容器
            otherCategoryContainer.removeAllViews()

            val grayColor = ContextCompat.getColor(requireContext(), R.color.gray_light)
            val pad = (8 * resources.displayMetrics.density).toInt()  // 减少间距从12dp到8dp
            val lastIndex = categories.size - 1

            for (i in categories.indices) {
                val cat = categories[i]
                val name = cat.name
                val isLast = i == lastIndex
                val tv = TextView(requireContext()).apply {
                    text = name
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(grayColor)
                    try { typeface = douyinTypeface } catch (e: Exception) {}
                    val rightPad = if (isLast) (16 * resources.displayMetrics.density).toInt() else pad  // 最后一个分类增加右侧间距16dp
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.MATCH_PARENT
                    ).apply {
                        gravity = android.view.Gravity.CENTER
                        setPadding(pad, 0, rightPad, 0)
                    }
                    gravity = android.view.Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    // 保存 id 到 tag，便于点击时直接使用
                    tag = cat.id
                    setOnClickListener {
                        // 先设置当前分类 id/type，然后再触发选中逻辑
                        currentCategoryId = cat.id
                        currentCategoryType = "admin"
                        selectCategory(this, name)
                    }
                }
                otherCategoryContainer.addView(tv)
            }

            // 重新设置分类标签的点击监听（包含占位符同步）
            setupCategoryTabs(requireView())
        } catch (e: Exception) {
            UnifiedToast.showErrorCenter(requireContext(), "加载失败，请重启应用", ColorTheme.DARK_TRANSPARENT)
        }
    }

    /**
     * 更新视觉样式：灰色为未选中，黑色加粗为选中
     */
    private fun updateCategoryVisuals() {
        val selectedColor = ContextCompat.getColor(requireContext(), R.color.black)
        val normalColor = ContextCompat.getColor(requireContext(), R.color.gray_light)

        // 推荐按钮
        // 推荐始终为黑色且加粗（不随选中改变颜色），并使用 fakeBold 增强粗体效果
        tabRecommend.setTextColor(selectedColor)
        tabRecommend.setTypeface(null, Typeface.BOLD)
        try { tabRecommend.paint.isFakeBoldText = true } catch (e: Exception) {}

        tabRecommendPlaceholder.setTextColor(selectedColor)
        tabRecommendPlaceholder.setTypeface(null, Typeface.BOLD)
        try { tabRecommendPlaceholder.paint.isFakeBoldText = true } catch (e: Exception) {}

        // 其他项（原始与占位符分别处理）
        for (i in 0 until otherCategoryContainer.childCount) {
            val orig = otherCategoryContainer.getChildAt(i) as? TextView
            val place = otherCategoryContainerPlaceholder.getChildAt(i) as? TextView
            if (orig != null) {
                if (orig.isSelected) {
                    orig.setTextColor(selectedColor); orig.setTypeface(null, Typeface.BOLD)
                } else {
                    orig.setTextColor(normalColor); orig.setTypeface(null, Typeface.NORMAL)
                }
            }
            if (place != null) {
                if (place.isSelected) {
                    place.setTextColor(selectedColor); place.setTypeface(null, Typeface.BOLD)
                } else {
                    place.setTextColor(normalColor); place.setTypeface(null, Typeface.NORMAL)
                }
            }
        }
    }

    /**
     * 设置滚动行为，实现粘性分类区效果
     */
    private fun setupScrollBehavior() {
        nestedScrollView.setOnScrollChangeListener { v: NestedScrollView?, scrollX: Int, scrollY: Int, oldScrollX: Int, oldScrollY: Int ->
            // 计算功能区底部位置（使用容器在滚动内容内的 top + 当前高度，保证粘性阈值在展开/收起后即时生效）
            val quickEntryBottom = quickEntryContainer.top + quickEntryContainer.height + (8 * resources.displayMetrics.density).toInt()

            // 当滚动超过功能区时，显示粘性分类区
            if (scrollY >= quickEntryBottom && !categorySticky) {
                stickyCategoryContainer.visibility = View.VISIBLE
                categoryRowPlaceholder.visibility = View.GONE
                categorySticky = true
                // 当分类区置顶时，商品页面滚动到第一行
                try {
                    productRecycler.scrollToPosition(0)
                } catch (e: Exception) {
                    // 安全兜底，避免滚动失败影响主流程
                }
            } else if (scrollY < quickEntryBottom && categorySticky) {
                stickyCategoryContainer.visibility = View.GONE
                categoryRowPlaceholder.visibility = View.VISIBLE
                categorySticky = false
            }

            // 同步粘性分类区的选中状态
            if (categorySticky) {
                syncStickyCategorySelection()
            }
        }
    }

    private fun measureHeights() {
        quickEntryContainer.post {
            quickEntryHeight = quickEntryContainer.measuredHeight
        }
        categoryRowPlaceholder.post {
            categoryHeight = categoryRowPlaceholder.measuredHeight
        }
    }

    private fun syncStickyCategorySelection() {
        // 同步推荐标签的选中状态
        tabRecommend.isSelected = tabRecommendPlaceholder.isSelected

        // 同步其他分类项的选中状态
        for (i in 0 until otherCategoryContainer.childCount) {
            val originalChild = otherCategoryContainer.getChildAt(i)
            val placeholderChild = otherCategoryContainerPlaceholder.getChildAt(i)
            if (originalChild is TextView && placeholderChild is TextView) {
                originalChild.isSelected = placeholderChild.isSelected
            }
        }
    }

    /**
     * 设置功能区五个入口的点击事件（我的订单在 onViewCreated 中已设置）
     */
    private fun setupQuickEntryClicks() {
        try {
            // 用 Glide 加载 AI 助手 GIF 动图（从 raw 加载保留动图；不调用 asGif() 让 Glide 自动解码为 GifDrawable 以正常播放动画）
            view?.findViewById<ImageView>(R.id.iconAiAssistant)?.let { imageView ->
                Glide.with(this).clear(imageView)
                Glide.with(this)
                    .load(R.raw.ai)
                    .fitCenter()
                    .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.NONE)
                    .into(imageView)
            }

            view?.findViewById<ImageView>(R.id.iconFollowBuy)?.setOnClickListener {
                try {
                    val intent = Intent(requireContext(), RankListActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    UnifiedToast.showErrorCenter(requireContext(), "无法打开，请重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
            view?.findViewById<ImageView>(R.id.iconAddress)?.setOnClickListener {
                // 检查登录状态
                val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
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
                    UnifiedToast.showCenter(requireContext(), "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }

                // 已登录，显示地址选择弹窗
                showAddressBottomSheet()
            }
            view?.findViewById<ImageView>(R.id.iconOpenShop)?.setOnClickListener {
                try {
                    val intent = Intent(requireContext(), ShopApplicationActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    UnifiedToast.showErrorCenter(requireContext(), "无法打开，请重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
            view?.findViewById<ImageView>(R.id.iconAiAssistant)?.setOnClickListener {
                // 检查登录状态
                val prefs = requireContext().getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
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
                    UnifiedToast.showCenter(requireContext(), "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return@setOnClickListener
                }

                // 已登录，打开AI助手页面
                try {
                    val intent = Intent(requireContext(), AiChatActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    UnifiedToast.showErrorCenter(requireContext(), "无法打开AI助手，请重试", ColorTheme.DARK_TRANSPARENT)
                }
            }
        } catch (e: Exception) {
            // 安全兜底，避免设置失败影响主流程
        }
    }

    private fun selectCategory(selectedView: TextView, categoryName: String) {
        // 更新视觉选中状态：清空所有选中，设置当前选中
        tabRecommend.isSelected = false
        tabRecommendPlaceholder.isSelected = false

        for (i in 0 until otherCategoryContainer.childCount) {
            otherCategoryContainer.getChildAt(i).isSelected = false
        }
        for (i in 0 until otherCategoryContainerPlaceholder.childCount) {
            otherCategoryContainerPlaceholder.getChildAt(i).isSelected = false
        }

        selectedView.isSelected = true

        // 根据选中的是哪个区域，同步另一个区域的选中状态
        if (selectedView == tabRecommend || otherCategoryContainer.indexOfChild(selectedView) >= 0) {
            // 选中的是粘性区域或滚动区域
            if (selectedView == tabRecommend) {
                tabRecommendPlaceholder.isSelected = true
            } else {
                val index = otherCategoryContainer.indexOfChild(selectedView)
                if (index >= 0 && index < otherCategoryContainerPlaceholder.childCount) {
                    otherCategoryContainerPlaceholder.getChildAt(index).isSelected = true
                }
            }
        } else if (selectedView == tabRecommendPlaceholder || otherCategoryContainerPlaceholder.indexOfChild(selectedView) >= 0) {
            // 选中的是占位符区域
            if (selectedView == tabRecommendPlaceholder) {
                tabRecommend.isSelected = true
            } else {
                val index = otherCategoryContainerPlaceholder.indexOfChild(selectedView)
                if (index >= 0 && index < otherCategoryContainer.childCount) {
                    otherCategoryContainer.getChildAt(index).isSelected = true
                }
            }
        }

        // 如果选中项在滑动容器中，确保其可见
        ensureTabVisible(selectedView)

        // 更新视觉样式（颜色与加粗）
        updateCategoryVisuals()

        // 设置当前分类信息
        // If the view has an explicit tag (category id) use it to set currentCategoryId/type.
        try {
            val tag = selectedView.tag
            if (tag is Long || tag is Int) {
                currentCategoryId = when (tag) {
                    is Long -> tag
                    is Int -> tag.toLong()
                    else -> null
                }
                currentCategoryType = "admin"
            } else {
                // fallback to name-based lookup
                setupCategoryInfo(categoryName)
            }
        } catch (e: Exception) {
            setupCategoryInfo(categoryName)
        }

        // 显示分类加载覆盖层（小转圈），骨架屏已移除
        showCategoryLoading()

        // 显示初始加载动画（如果是首次加载）
        if (isInitialLoad) {
            initialLoadingContainer.visibility = View.VISIBLE
            productRecycler.visibility = View.GONE
            emptyStateContainer.visibility = View.GONE
        }

        // 加载商品数据
        loadProductsForCategory(categoryName)
        hideCategoryLoading()
        // 首次加载完成后可以允许后续选择折叠快捷入口
        isInitialLoad = false
    }

    /**
     * 确保选中的 tab 在 HorizontalScrollView 中可见（平滑滚动）
     */
    private fun ensureTabVisible(tab: View) {
        try {
            // 如果是推荐，推荐是固定的，不需要滚动
            if (tab == tabRecommend || tab == tabRecommendPlaceholder) return

            // 确定使用哪个滚动容器
            val scrollView = if (otherCategoryContainer.indexOfChild(tab) >= 0) {
                otherCategoryScroll
            } else {
                otherCategoryScrollPlaceholder
            }

            // 计算子视图相对于容器的左边位置
            var scrollX = tab.left - (scrollView.width / 2 - tab.width / 2)
            if (scrollX < 0) scrollX = 0
            scrollView.smoothScrollTo(scrollX, 0)
        } catch (e: Exception) {
            // 安全兜底：忽略滚动错误
        }
    }



    // skeleton screen removed

    private fun showCategoryLoading() {
        try {
            // Post to ensure visibility change happens on UI thread and after layout pass
            categoryLoadingOverlay.post {
                // 隐藏商品区内容，只显示加载覆盖层
                try {
                    productRecycler.visibility = View.GONE
                    emptyStateContainer.visibility = View.GONE
                } catch (e: Exception) {}
                categoryLoadingOverlay.visibility = View.VISIBLE
                // 确保覆盖层在 contentContainer 顶层
                try { contentContainer.bringChildToFront(categoryLoadingOverlay) } catch (e: Exception) {}
                categoryLoadingOverlay.invalidate()
                categoryLoadingOverlay.requestLayout()
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun hideCategoryLoading() {
        try {
            categoryLoadingOverlay.post {
                categoryLoadingOverlay.visibility = View.GONE
                // 不要在这里直接控制RecyclerView的显示，由updateProductAdapter来处理
                // 将 overlay 移回以避免影响后续布局层级
                try { contentContainer.removeView(categoryLoadingOverlay); contentContainer.addView(categoryLoadingOverlay) } catch (e: Exception) {}
            }
        } catch (e: Exception) {
            // ignore
        }
    }

    private fun loadProductsForCategory(category: String, isLoadMore: Boolean = false) {
        if (isLoadingMore && isLoadMore) return
        if (!isLoadMore) {
            // 重置分页状态
            currentPage = 1
            hasMorePages = true
            allProducts.clear()
            currentCategoryName = category
        } else {
            if (!hasMorePages) return
            currentPage++
        }

        isLoadingMore = true

        try {
            val mallApi = ApiClient.createService(MallApi::class.java)
            val call = when {
                // 推荐分类 - 获取全部分类商品（所有上架商品）
                category == "推荐" -> {
                    mallApi.getProducts(
                        page = currentPage,
                        pageSize = pageSize,
                        isActive = true,
                        storeActiveOnly = true
                    )
                }
                // 根据分类ID获取商品
                currentCategoryId != null && currentCategoryType != null -> {
                    mallApi.getProductsByCategory(
                        categoryId = currentCategoryId!!,
                        categoryType = currentCategoryType!!,
                        page = currentPage,
                        pageSize = pageSize
                    )
                }
                // 默认获取所有商品
                else -> {
                    mallApi.getProducts(
                        page = currentPage,
                        pageSize = pageSize,
                        isActive = true,
                        storeActiveOnly = true
                    )
                }
            }

            call.enqueue(object : Callback<ApiResponse<ProductPageResponse>> {
                override fun onResponse(
                    call: Call<ApiResponse<ProductPageResponse>>,
                    response: Response<ApiResponse<ProductPageResponse>>
                ) {
                    try {
                        if (response.isSuccessful) {
                            val apiResponse = response.body()
                            if (apiResponse?.code == 200 && apiResponse.data != null) {
                                val productPage = apiResponse.data
                                val newProducts = productPage.products

                                if (!isLoadMore) {
                                    allProducts.clear()
                                }
                                allProducts.addAll(newProducts)

                                // 更新分页状态
                                hasMorePages = productPage.hasNextPage

                                // 更新或创建适配器
                                updateProductAdapter()
                            } else {
                                val errorMsg = apiResponse?.message ?: "服务器返回错误"
                                UnifiedToast.showErrorCenter(requireContext(), "获取商品失败：$errorMsg", ColorTheme.DARK_TRANSPARENT)
                            }
                        } else {
                            UnifiedToast.showErrorCenter(requireContext(), "网络请求失败，请检查网络连接", ColorTheme.DARK_TRANSPARENT)
                        }
                    } catch (e: Exception) {
                        UnifiedToast.showErrorCenter(requireContext(), "数据解析失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                    } finally {
                        isLoadingMore = false
                    }
                }

                override fun onFailure(call: Call<ApiResponse<ProductPageResponse>>, t: Throwable) {
                    try {
                        UnifiedToast.showErrorCenter(requireContext(), "获取商品失败，请检查网络连接", ColorTheme.DARK_TRANSPARENT)
                    } finally {
                        isLoadingMore = false
                    }
                }
            })
        } catch (e: Exception) {
            UnifiedToast.showErrorCenter(requireContext(), "初始化加载失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
            isLoadingMore = false
        }
    }

    private fun updateProductAdapter() {
        val adapter = MallAdapter(allProducts) { product ->
            try {
                val intent = android.content.Intent(requireContext(), ProductDetailActivity::class.java)
                intent.putExtra("productId", product.id)
                startActivity(intent)
            } catch (e: Exception) {
                UnifiedToast.showErrorCenter(requireContext(), "无法打开商品详情，请重试", ColorTheme.DARK_TRANSPARENT)
            }
        }
        productRecycler.adapter = adapter

        // 控制初始加载动画、空状态和商品列表的显示
        if (allProducts.isEmpty()) {
            // 没有商品时，隐藏初始加载动画和商品列表，显示空状态
            initialLoadingContainer.visibility = View.GONE
            productRecycler.visibility = View.GONE
            emptyStateContainer.visibility = View.VISIBLE
            // 根据当前分类设置不同的空状态文本
            emptyStateText.text = when (currentCategoryName) {
                "推荐" -> "暂无推荐商品"
                else -> "该分类暂无商品"
            }
        } else {
            // 有商品时，隐藏初始加载动画和空状态，显示商品列表
            initialLoadingContainer.visibility = View.GONE
            emptyStateContainer.visibility = View.GONE
            productRecycler.visibility = View.VISIBLE
        }

        // 如果这是初始加载完成，重置初始加载标志
        if (isInitialLoad) {
            isInitialLoad = false
        }
    }

    /**
     * 根据分类名称设置分类信息
     * 推荐分类显示全部分类的商品，其他分类根据分类ID筛选
     */
    private fun setupCategoryInfo(categoryName: String) {
        when (categoryName) {
            "推荐" -> {
                // 推荐显示全部分类商品，不设置分类ID
                currentCategoryId = null
                currentCategoryType = null
            }
            else -> {
                // 根据分类名称查找对应的分类ID和类型
                val category = systemCategories.find { it.name == categoryName }
                if (category != null) {
                    currentCategoryId = category.id
                    currentCategoryType = "admin" // 系统分类
                } else {
                    // 如果找不到对应的分类，清空参数
                    currentCategoryId = null
                    currentCategoryType = null
                }
            }
        }
    }

    /**
     * 执行搜索
     */
    private fun performSearch() {
        val keyword = searchInput.text.toString().trim()

        if (keyword.isEmpty()) {
            UnifiedToast.showCenter(requireContext(), "请输入搜索关键词", ColorTheme.DARK_TRANSPARENT)
            return
        }

        // 收起键盘
        val imm = requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)

        // 显示加载状态
        showCategoryLoading()

        if (allProducts.isEmpty() && !isInitialLoad) {
            initialLoadingContainer.visibility = View.VISIBLE
            productRecycler.visibility = View.GONE
            emptyStateContainer.visibility = View.GONE
        }

        // 执行搜索
        searchProducts(keyword)
    }

    /**
     * 搜索商品
     */
    private fun searchProducts(keyword: String) {
        if (isLoadingMore) return

        // 重置分页状态
        currentPage = 1
        hasMorePages = true
        allProducts.clear()

        isLoadingMore = true

        try {
            val mallApi = ApiClient.createService(MallApi::class.java)
            val call = mallApi.searchProducts(
                keyword = keyword,
                categoryId = currentCategoryId,
                categoryType = currentCategoryType,
                page = currentPage,
                pageSize = pageSize
            )

            call.enqueue(object : Callback<ApiResponse<ProductPageResponse>> {
                override fun onResponse(
                    call: Call<ApiResponse<ProductPageResponse>>,
                    response: Response<ApiResponse<ProductPageResponse>>
                ) {
                    try {
                        if (response.isSuccessful) {
                            val apiResponse = response.body()
                            if (apiResponse?.code == 200 && apiResponse.data != null) {
                                val productPage = apiResponse.data
                                val newProducts = productPage.products

                                allProducts.addAll(newProducts)

                                // 更新分页状态
                                hasMorePages = productPage.hasNextPage

                                // 更新或创建适配器
                                updateProductAdapter()
                            } else {
                                val errorMsg = apiResponse?.message ?: "服务器返回错误"
                                UnifiedToast.showErrorCenter(requireContext(), "搜索失败：$errorMsg", ColorTheme.DARK_TRANSPARENT)
                                showEmptyState("搜索失败，请重试")
                            }
                        } else {
                            UnifiedToast.showErrorCenter(requireContext(), "网络请求失败，请检查网络连接", ColorTheme.DARK_TRANSPARENT)
                            showEmptyState("网络请求失败")
                        }
                    } catch (e: Exception) {
                        UnifiedToast.showErrorCenter(requireContext(), "数据解析失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
                        showEmptyState("搜索失败")
                    } finally {
                        isLoadingMore = false
                        hideCategoryLoading()
                    }
                }

                override fun onFailure(call: Call<ApiResponse<ProductPageResponse>>, t: Throwable) {
                    try {
                        UnifiedToast.showErrorCenter(requireContext(), "搜索失败，请检查网络连接", ColorTheme.DARK_TRANSPARENT)
                        showEmptyState("网络连接失败")
                    } finally {
                        isLoadingMore = false
                        hideCategoryLoading()
                    }
                }
            })
        } catch (e: Exception) {
            UnifiedToast.showErrorCenter(requireContext(), "搜索失败，请稍后重试", ColorTheme.DARK_TRANSPARENT)
            showEmptyState("搜索初始化失败")
            isLoadingMore = false
            hideCategoryLoading()
        }
    }

    /**
     * 显示空状态
     */
    private fun showEmptyState(message: String) {
        initialLoadingContainer.visibility = View.GONE
        productRecycler.visibility = View.GONE
        emptyStateContainer.visibility = View.VISIBLE
        emptyStateText.text = message
    }

    /**
     * 更新购物车红点
     */
    private fun updateCartBadge() {
        try {
            val context = activity ?: return
            val prefs = context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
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

            val api = ApiClient.createService(MallApi::class.java)
            api.getCart(userId).enqueue(object : Callback<Map<String, Any>> {
                override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                    try {
                        if (!isAdded || activity == null) return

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
                        if (isAdded && activity != null) {
                            cartBadge.visibility = View.GONE
                        }
                    }
                }

                override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                    if (isAdded && activity != null) {
                        cartBadge.visibility = View.GONE
                    }
                }
            })
        } catch (e: Exception) {
            cartBadge.visibility = View.GONE
        }
    }

    /**
     * 显示地址选择底部弹窗
     */
    private fun showAddressBottomSheet() {
        try {
            addressDialog = BottomSheetDialog(requireContext(), R.style.TransparentBottomSheetDialog)
            val sheetView = layoutInflater.inflate(R.layout.bottom_sheet_address, null)
            addressRecyclerView = sheetView.findViewById(R.id.addressesList)
            val addBtn = sheetView.findViewById<View>(R.id.addAddressBtn)
            val loadingView = sheetView.findViewById<View>(R.id.addressLoadingView)

            // 显示加载状态
            loadingView.visibility = View.VISIBLE
            addressRecyclerView?.visibility = View.GONE

            // 异步加载地址
            lifecycleScope.launch {
                val addresses = loadAddressesFromApi()
                loadingView.visibility = View.GONE
                if (addresses.isNotEmpty()) {
                    addressRecyclerView?.visibility = View.VISIBLE
                } else {
                    addressRecyclerView?.visibility = View.VISIBLE
                }

                // 设置 RecyclerView
                addressRecyclerView?.apply {
                    layoutManager = LinearLayoutManager(requireContext())
                    val prefs = requireContext().getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
                    val selectedAddressId = prefs.getLong("selected_address_id", -1L)
                    adapter = AddressAdapter(addresses, selectedAddressId)
                }
            }

            addBtn.setOnClickListener {
                try {
                    // 跳转到新建地址页面
                    val intent = Intent(requireContext(), AddAddressActivity::class.java)
                    startActivity(intent)
                    addressDialog?.dismiss()
                } catch (e: Exception) {
                    try {
                        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                            .setTitle("添加地址")
                            .setMessage("请前往\"我的收货地址\"页面添加新地址")
                            .setPositiveButton("确定", null)
                            .show()
                    } catch (_: Exception) {}
                }
            }

            addressDialog?.setContentView(sheetView)
            addressDialog?.show()
            try { addressDialog?.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)) } catch (_: Exception) {}
            try {
                val outer = addressDialog?.findViewById<android.widget.FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
                if (outer != null) {
                    try { outer.setBackgroundResource(android.R.color.transparent) } catch (_: Exception) {}
                    try { outer.setPadding(0, 0, 0, 0) } catch (_: Exception) {}
                    val behavior = BottomSheetBehavior.from(outer)
                    try { behavior.isDraggable = true } catch (_: Exception) {}
                    try { behavior.state = BottomSheetBehavior.STATE_EXPANDED } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        } catch (e: Exception) {
            UnifiedToast.showErrorCenter(requireContext(), "无法打开地址页面", ColorTheme.DARK_TRANSPARENT)
        }
    }

    /**
     * 从服务器API获取地址列表
     */
    private suspend fun loadAddressesFromApi(): List<AddressResponse> {
        val prefs = requireContext().getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
        val token = prefs.getString("user_token", "") ?: ""
        if (token.isEmpty()) {
            return emptyList()
        }

        val api = ApiClient.createService(UserApiService::class.java)
        val response = api.getAddresses()

        if (response.isSuccessful && response.body()?.code == 200) {
            return response.body()?.data ?: emptyList()
        } else {
            return emptyList()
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
            val prefs = requireContext().getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)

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
            holder.detail.text = addr.address ?: ""
            holder.namePhone.text = buildString {
                addr.recipient?.takeIf { it.isNotEmpty() }?.let { append(it) }
                addr.phone?.takeIf { it.isNotEmpty() }?.let {
                    if (isNotEmpty()) append("  ")
                    append(it)
                }
            }

            val isDefault = addr.isDefault || addr.id == selectedAddressId
            holder.actionSetDefaultText.visibility = if (isDefault) View.GONE else View.VISIBLE
            holder.actionCurrentTag.visibility = if (isDefault) View.VISIBLE else View.GONE

            // 点击整个item选中地址
            holder.itemView.setOnClickListener {
                val editor = prefs.edit()
                editor.putLong("selected_address_id", addr.id)
                editor.apply()
                addressDialog?.dismiss()
            }

            // 设置默认地址
            holder.actionSetDefaultText.setOnClickListener {
                lifecycleScope.launch {
                    val success = setDefaultAddressOnServer(addr.id)
                    if (success) {
                        val editor = prefs.edit()
                        editor.putLong("selected_address_id", addr.id)
                        editor.apply()
                        notifyDataSetChanged()
                    } else {
                        UnifiedToast.showErrorCenter(requireContext(), "设置失败", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            }

            // 编辑地址
            holder.actionEdit.setOnClickListener {
                try {
                    val intent = Intent(requireContext(), AddAddressActivity::class.java).apply {
                        putExtra(AddAddressActivity.EXTRA_IS_EDIT, true)
                        putExtra(AddAddressActivity.EXTRA_ADDRESS_ID, addr.id)
                    }
                    startActivity(intent)
                    addressDialog?.dismiss()
                } catch (e: Exception) {
                    UnifiedToast.showErrorCenter(requireContext(), "无法编辑地址", ColorTheme.DARK_TRANSPARENT)
                }
            }

            // 删除地址
            holder.actionDelete.setOnClickListener {
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("删除地址")
                    .setMessage("确定要删除该地址吗？")
                    .setPositiveButton("删除") { _, _ ->
                        lifecycleScope.launch {
                            val success = deleteAddressFromServer(addr.id)
                            if (success) {
                                addresses = addresses.filter { it.id != addr.id }
                                notifyDataSetChanged()
                            } else {
                                UnifiedToast.showErrorCenter(requireContext(), "删除失败", ColorTheme.DARK_TRANSPARENT)
                            }
                        }
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }

            // 复制地址
            holder.actionCopy.setOnClickListener {
                val fullAddress = buildString {
                    append(holder.region.text)
                    append(" ")
                    append(holder.detail.text)
                    append(" ")
                    append(holder.namePhone.text)
                }
                val clipboard = requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                val clip = android.content.ClipData.newPlainText("address", fullAddress)
                clipboard.setPrimaryClip(clip)
                UnifiedToast.showCenter(requireContext(), "地址已复制", ColorTheme.DARK_TRANSPARENT)
            }
        }

        override fun getItemCount(): Int = addresses.size
    }

    /**
     * 从服务器删除地址
     */
    private suspend fun deleteAddressFromServer(addressId: Long): Boolean {
        try {
            val api = ApiClient.createService(UserApiService::class.java)
            val response = api.deleteAddress(addressId)
            return response.isSuccessful && response.body()?.code == 200
        } catch (e: Exception) {
            return false
        }
    }

    /**
     * 设置默认地址
     */
    private suspend fun setDefaultAddressOnServer(addressId: Long): Boolean {
        try {
            val api = ApiClient.createService(UserApiService::class.java)
            val response = api.setDefaultAddress(addressId)
            return response.isSuccessful && response.body()?.code == 200
        } catch (e: Exception) {
            return false
        }
    }
}


