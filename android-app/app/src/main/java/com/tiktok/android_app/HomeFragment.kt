package com.tiktok.android_app

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.core.widget.NestedScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapters.HotSellingAdapter
import com.tiktok.android_app.adapters.RankingAdapter
import com.tiktok.android_app.adapters.RecommendAdapter
import com.tiktok.android_app.model.ProductItem
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.ApiClient
import android.content.Intent
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

enum class RankingTab {
    SALES, REVIEW, NEW
}

class HomeFragment : Fragment() {

    private lateinit var scrollView: NestedScrollView
    private lateinit var homeRankingContainer: LinearLayout
    private lateinit var homeRankingRv: RecyclerView
    private lateinit var rankTabSales: TextView
    private lateinit var rankTabReview: TextView
    private lateinit var rankTabNew: TextView
    private lateinit var youMayLikeContainer: LinearLayout
    private lateinit var youMayLikeRv: RecyclerView
    private lateinit var youMayLikeRefresh: View
    private var youMayLikeArrow: android.widget.ImageView? = null
    private lateinit var hotSellingContainer: LinearLayout
    private lateinit var hotSellingRv: RecyclerView
    private lateinit var hotSellingProgress: ProgressBar
    private lateinit var hotSellingLoadMore: TextView

    private val api by lazy { ApiClient.createService(MallApi::class.java) }

    // ranking data
    private var rankingLoaded: Boolean = false
    private var salesTop: List<ProductItem> = emptyList()
    private var reviewTop: List<ProductItem> = emptyList()
    private var newTop: List<ProductItem> = emptyList()
    private lateinit var rankingAdapter: RankingAdapter
    private var currentRankingTab: RankingTab = RankingTab.SALES

    // you may like data
    private var youMayLikePage: Int = 1
    private val youMayLikePageSize = 3
    private lateinit var youMayLikeAdapter: RecommendAdapter
    // track shown ids to avoid repeats until pool exhausted
    private val youMayLikeSeenIds: MutableSet<Long> = mutableSetOf()
    private var youMayLikeLastShownIds: List<Long> = emptyList()

    // hot selling data
    private var hotSellingAll: List<ProductItem> = emptyList()
    private val hotSellingDisplayed: MutableList<ProductItem> = ArrayList()
    private var hotSellingPageIndex: Int = 0
    // show 3 rows x 2 columns = 6 items per page
    private val hotSellingPageSize: Int = 6
    private lateinit var hotSellingAdapter: HotSellingAdapter
    private var hotSellingItemHeightPx: Int = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initializeViews(view)
        setupScrollView()
        loadInitialData()
    }

    override fun onResume() {
        super.onResume()
        // Reload ranking data when returning to this fragment
        // Check if ranking adapter is initialized and has no data, then reload
        if (::rankingAdapter.isInitialized && rankingAdapter.getItemCount() == 0) {
            loadRankingLists()
        }
        // Reload "You may like" if adapter exists but has no items
        if (::youMayLikeAdapter.isInitialized && youMayLikeAdapter.itemCount == 0) {
            // ensure page starts at 1 for initial load
            if (youMayLikePage < 1) youMayLikePage = 1
            loadYouMayLike()
        }
    }

    private fun initializeViews(view: View) {
        scrollView = view.findViewById(R.id.homeScrollView)
        homeRankingContainer = view.findViewById(R.id.homeRankingContainer)
        homeRankingRv = view.findViewById(R.id.homeRankingRv)
        rankTabSales = view.findViewById(R.id.rank_tab_sales)
        rankTabReview = view.findViewById(R.id.rank_tab_review)
        rankTabNew = view.findViewById(R.id.rank_tab_new)
        youMayLikeContainer = view.findViewById(R.id.youMayLikeContainer)
        youMayLikeRv = view.findViewById(R.id.youMayLikeRv)
        youMayLikeRefresh = view.findViewById(R.id.youMayLikeRefresh)
        youMayLikeArrow = view.findViewById(R.id.youMayLikeArrow)
        hotSellingContainer = view.findViewById(R.id.hotSellingContainer)
        hotSellingRv = view.findViewById(R.id.hotSellingRv)
        hotSellingProgress = view.findViewById(R.id.hotSellingProgress)
        hotSellingLoadMore = view.findViewById(R.id.hotSellingLoadMore)

        // Setup ranking RecyclerView
        homeRankingRv.layoutManager = LinearLayoutManager(context)
        rankingAdapter = RankingAdapter(emptyList()) { item -> openProductDetail(item.id) }
        homeRankingRv.adapter = rankingAdapter

        // Setup you may like RecyclerView
        // Show three items side-by-side occupying the full width; no horizontal scrolling.
        youMayLikeRv.layoutManager = androidx.recyclerview.widget.GridLayoutManager(context, 3)
        youMayLikeAdapter = RecommendAdapter(emptyList()) { item -> openProductDetail(item.id) }
        youMayLikeRv.adapter = youMayLikeAdapter

        // Setup hot selling RecyclerView
        hotSellingRv.layoutManager = GridLayoutManager(context, 2)
        hotSellingAdapter = HotSellingAdapter(emptyList()) { item -> openProductDetail(item.id) }
        hotSellingRv.adapter = hotSellingAdapter

        // Calculate and set RecyclerView height to exactly 3 rows of items to avoid clipping.
        try {
            val inflater = LayoutInflater.from(context)
            val sample = inflater.inflate(R.layout.item_hot_product, null)
            // measure sample view
            val widthSpec = View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels / 2, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            sample.measure(widthSpec, heightSpec)
            val itemHeightPx = sample.measuredHeight
            if (itemHeightPx > 0) {
                hotSellingItemHeightPx = itemHeightPx
                val desiredHeight = itemHeightPx * 3 + hotSellingRv.paddingTop + hotSellingRv.paddingBottom
                val lp = hotSellingRv.layoutParams
                lp.height = desiredHeight
                hotSellingRv.layoutParams = lp
            }
        } catch (_: Exception) {}

        // Setup refresh button with smooth crossfade animation and rotating arrow
        youMayLikeRefresh.setOnClickListener {
            try {
                // rotate arrow once
                try {
                    youMayLikeArrow?.animate()?.rotationBy(360f)?.setDuration(400)?.start()
                } catch (_: Exception) {}
                // fade out current items, then request next page and fade in
                youMayLikeRv.animate().cancel()
                youMayLikeRv.animate().alpha(0f).setDuration(180).withEndAction {
                    youMayLikePage = if (youMayLikePage < 1) 1 else youMayLikePage + 1
                    loadYouMayLike(animateIn = true)
                }
            } catch (_: Exception) {
                youMayLikePage = if (youMayLikePage < 1) 1 else youMayLikePage + 1
                loadYouMayLike(animateIn = true)
            }
        }

        // Setup load more button: only trigger when clickable (we toggle it when data loads)
        hotSellingLoadMore.setOnClickListener {
            try {
                if (hotSellingLoadMore.isClickable) loadNextHotSellingPage()
            } catch (_: Exception) {}
        }

        // Setup ranking tab click listeners
        rankTabSales.setOnClickListener { switchRankingTab(RankingTab.SALES) }
        rankTabReview.setOnClickListener { switchRankingTab(RankingTab.REVIEW) }
        rankTabNew.setOnClickListener { switchRankingTab(RankingTab.NEW) }

        // Set initial tab visual state
        updateTabVisualState()
    }

    private fun setupScrollView() {
        // Enable scrolling for home page
        scrollView.setOnTouchListener(null)
        scrollView.requestDisallowInterceptTouchEvent(false)
    }

    private fun loadInitialData() {
        // Load ranking lists
        loadRankingLists()
        // Load you may like
        loadYouMayLike()
        // Load hot selling
        loadHotSelling(true)
    }

    private fun loadRankingLists() {
        if (rankingLoaded) return
        try {
            // ensure we pass storeId correctly
            val sidTmp = (activity as? StoreActivity)?.storeId ?: 0L
            val sidArg = if (sidTmp > 0L) sidTmp else null
            api.getProducts(page = 1, pageSize = 200, storeId = sidArg)
                .enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                    override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                        try {
                            val body = response.body()?.data
                            val list = body?.products ?: emptyList()
                            val mapped = mutableListOf<Pair<Int, ProductItem>>()
                            for ((idx, p) in list.withIndex()) {
                                try {
                                    val id = p.id
                                    val title = p.title ?: ""
                                    val displayPrice = calculateDisplayPrice(p)
                                    val img = p.coverImage ?: p.images?.firstOrNull() ?: ""
                                    val sales = p.sales
                                    val createdAt = p.createdAt
                                    if (id > 0) {
                                        mapped.add(Pair(idx, ProductItem(id, title, displayPrice, img, sales, createdAt, p.categoryId, p.categoryType)))
                                    }
                                } catch (_: Exception) {}
                            }
                            // hot sales: sort by sales desc, tie-break by original index (earlier first)
                            val salesSorted = mapped.sortedWith(compareByDescending<Pair<Int, ProductItem>> { it.second.sales ?: 0L }.thenBy { it.first })
                            salesTop = salesSorted.map { it.second }.filter { it.id > 0L }.take(3)
                            // good reviews: backend model lacks review count; fallback to sales ordering (stable)
                            val reviewSorted = mapped.sortedWith(compareByDescending<Pair<Int, ProductItem>> { it.second.sales ?: 0L }.thenBy { it.first })
                            reviewTop = reviewSorted.map { it.second }.filter { it.id > 0L }.take(3)
                            // new products: createdAt earliest (ascending). If createdAt missing treat as ""
                            val newSorted = mapped.sortedWith(Comparator { a, b ->
                                val ca = a.second.createdAt ?: ""
                                val cb = b.second.createdAt ?: ""
                                if (ca == cb) a.first - b.first else ca.compareTo(cb)
                            })
                            newTop = newSorted.map { it.second }.filter { it.id > 0L }.take(3)
                            rankingLoaded = true
                            activity?.runOnUiThread {
                                try {
                                    updateRankingDisplay()
                                } catch (_: Exception) {}
                            }
                        } catch (_: Exception) {}
                    }
                    override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {
                        // ignore failures silently
                    }
                })
        } catch (_: Exception) {}
    }

    private fun loadYouMayLike(animateIn: Boolean = false) {
        try {
            // keep container visible to avoid height collapse during transition
            activity?.runOnUiThread { youMayLikeContainer.visibility = View.VISIBLE }

            // always request first page as candidate pool; avoid paginating into empty pages
            val pageToRequest = 1
            // request a larger candidate pool so we can choose non-repeating items
            api.getProducts(page = pageToRequest, pageSize = 50, storeId = if ((activity as? StoreActivity)?.storeId ?: 0 > 0) (activity as? StoreActivity)?.storeId else null)
                .enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                    override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                        try {
                            val list = response.body()?.data?.products ?: emptyList()
                            try { android.util.Log.d("HomeFragment", "loadHotSelling: api returned count=${list.size}, ids=${list.map { it.id }}") } catch (_: Exception) {}
                            // mapped already declared above
                            val mapped = list.map { p ->
                                ProductItem(p.id, p.title ?: "", calculateDisplayPrice(p), p.coverImage ?: p.images?.firstOrNull() ?: "", p.sales, p.createdAt, p.categoryId, p.categoryType)
                            }
                            activity?.runOnUiThread {
                                try {
                                    // prefer categories from user order history if stored in SharedPreferences
                                    val storeId = (activity as? StoreActivity)?.storeId ?: 0L
                                    val prefs = activity?.getSharedPreferences("user_prefs", android.content.Context.MODE_PRIVATE)
                                    val prefKey = "preferred_store_${storeId}_categories"
                                    val prefString = prefs?.getString(prefKey, null)
                                    val preferredCategoryIds: List<Long> = prefString?.split(",")?.mapNotNull {
                                        try { it.trim().toLong() } catch (_: Exception) { null }
                                    } ?: emptyList()

                                    // build candidate ordering: preferred categories first
                                    val prioritized = if (preferredCategoryIds.isNotEmpty()) {
                                        val preferredList = mapped.filter { it.categoryId != null && preferredCategoryIds.contains(it.categoryId) }
                                        val others = mapped.filter { it.categoryId == null || !preferredCategoryIds.contains(it.categoryId) }
                                        preferredList + others
                                    } else {
                                        mapped
                                    }

                                    val pool = prioritized.distinctBy { it.id }
                                    val desired = youMayLikePageSize
                                    val pick = mutableListOf<ProductItem>()

                                    if (pool.isEmpty()) {
                                        // nothing to show - keep existing adapter items to avoid empty jump
                                    } else if (pool.size <= desired) {
                                        // if pool smaller or equal desired, show them
                                        pick.addAll(pool.take(desired))
                                        youMayLikeAdapter.updateItems(pick)
                                    } else {
                                        // try to pick items not equal to last shown set
                                        val notLast = pool.filter { !youMayLikeLastShownIds.contains(it.id) }
                                        pick.addAll(notLast.take(desired))
                                        if (pick.size < desired) {
                                            // fill remaining from pool (excluding duplicates)
                                            for (p in pool) {
                                                if (pick.size >= desired) break
                                                if (!pick.any { it.id == p.id }) pick.add(p)
                                            }
                                        }
                                        // if pick equals lastShown (IDs equal), rotate window to get a different set
                                        val pickIds = pick.map { it.id }
                                        if (pickIds.toSet() == youMayLikeLastShownIds.toSet()) {
                                            // rotate starting index by 1 to get a new window
                                            val startIndex = (pool.indexOfFirst { it.id == youMayLikeLastShownIds.firstOrNull() } + 1) % pool.size
                                            pick.clear()
                                            var idx = startIndex
                                            while (pick.size < desired) {
                                                val p = pool[idx % pool.size]
                                                if (!pick.any { it.id == p.id }) pick.add(p)
                                                idx++
                                            }
                                        }
                                        youMayLikeAdapter.updateItems(pick)
                                    }

                                    // ensure the lastShownIds reflect 'pick' when we have it
                                    try {
                                        if (pick.isNotEmpty()) youMayLikeLastShownIds = pick.map { it.id }
                                    } catch (_: Exception) {}

                                    if (animateIn) {
                                        youMayLikeRv.alpha = 0f
                                        youMayLikeRv.animate().alpha(1f).setDuration(180).start()
                                    } else {
                                        youMayLikeRv.alpha = 1f
                                    }
                                    youMayLikeContainer.visibility = View.VISIBLE
                                    // keep page fixed to 1 to avoid fetching empty subsequent pages
                                    youMayLikePage = 1
                                } catch (_: Exception) {}
                            }
                        } catch (_: Exception) {
                            activity?.runOnUiThread {
                                // on error, keep previous items visible to avoid sudden empty state
                                youMayLikeRv.alpha = 1f
                                youMayLikeContainer.visibility = View.VISIBLE
                            }
                        }
                    }

                    override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {
                        activity?.runOnUiThread {
                            // on network failure, keep previous items visible
                            youMayLikeRv.alpha = 1f
                            youMayLikeContainer.visibility = View.VISIBLE
                        }
                    }
                })
        } catch (_: Exception) {
            activity?.runOnUiThread {
                // on unexpected exception, keep previous items visible
                youMayLikeRv.alpha = 1f
                youMayLikeContainer.visibility = View.VISIBLE
            }
        }
    }

    private fun loadHotSelling(reset: Boolean = true) {
        if (reset) {
            hotSellingPageIndex = 0
            hotSellingAll = emptyList()
            hotSellingDisplayed.clear()
            activity?.runOnUiThread {
                hotSellingAdapter.updateItems(emptyList())
                hotSellingProgress.visibility = View.VISIBLE
            }
        } else {
            activity?.runOnUiThread { hotSellingProgress.visibility = View.VISIBLE }
        }
        try {
            val sidTmp = (activity as? StoreActivity)?.storeId ?: 0L
            val sidArg = if (sidTmp > 0L) sidTmp else null
            api.getProducts(page = 1, pageSize = 200, storeId = sidArg)
                .enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                    override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                        try {
                            val list = response.body()?.data?.products ?: emptyList()
                            val mapped = list.mapIndexed { idx, p ->
                                ProductItem(p.id, p.title ?: "", calculateDisplayPrice(p), p.coverImage ?: p.images?.firstOrNull() ?: "", p.sales, p.createdAt)
                            }
                            // sort by sales desc, tie-break by original index to keep stable order
                            val sorted = mapped.withIndex()
                                .sortedWith(
                                    compareByDescending<IndexedValue<ProductItem>> { it.value.sales ?: 0L }
                                        .thenBy { it.index }
                                )
                                .map { it.value }
                            hotSellingAll = sorted
                            activity?.runOnUiThread {
                                hotSellingProgress.visibility = View.GONE
                                if (hotSellingAll.isNotEmpty()) {
                                    hotSellingContainer.visibility = View.VISIBLE
                                    // show first page
                                    hotSellingDisplayed.clear()
                                    hotSellingPageIndex = 0
                                    val first = hotSellingAll.slice(0 until kotlin.math.min(hotSellingPageSize, hotSellingAll.size))
                                    hotSellingDisplayed.addAll(first)
                                    hotSellingAdapter.updateItems(hotSellingDisplayed)
                                    // show load more area and set text/clickable depending on whether there are more items
                                    hotSellingLoadMore.visibility = View.VISIBLE
                                    if (hotSellingAll.size > hotSellingDisplayed.size) {
                                        hotSellingLoadMore.text = "加载更多"
                                        hotSellingLoadMore.isClickable = true
                                        hotSellingLoadMore.setTextColor(resources.getColor(R.color.red, null))
                                    } else {
                                        hotSellingLoadMore.text = "暂无更多"
                                        hotSellingLoadMore.isClickable = false
                                        hotSellingLoadMore.setTextColor(resources.getColor(R.color.gray_light, null))
                                    }
                                } else {
                                    hotSellingContainer.visibility = View.GONE
                                }
                            }
                        } catch (_: Exception) {
                            activity?.runOnUiThread { hotSellingProgress.visibility = View.GONE }
                        }
                    }
                    override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {
                        activity?.runOnUiThread { hotSellingProgress.visibility = View.GONE }
                    }
                })
        } catch (_: Exception) {
            activity?.runOnUiThread { hotSellingProgress.visibility = View.GONE }
        }
    }

    private fun loadNextHotSellingPage() {
        try {
            android.util.Log.d("HomeFragment", "loadNextHotSellingPage invoked")
            val total = hotSellingAll.size
            android.util.Log.d("HomeFragment", "loadNextHotSellingPage: total=$total displayed=${hotSellingDisplayed.size}")
            if (total == 0) {
                // nothing fetched yet - trigger initial load
                loadHotSelling(true)
                return
            }
            val already = hotSellingDisplayed.size
            android.util.Log.d("HomeFragment", "loadNextHotSellingPage: already=$already")
            if (already >= total) return
            val nextStart = already
            val nextEnd = kotlin.math.min(nextStart + hotSellingPageSize, total)
            val nextBatch = hotSellingAll.subList(nextStart, nextEnd)

            // show localized loading UI
            activity?.runOnUiThread {
                hotSellingLoadMore.visibility = View.GONE
                hotSellingProgress.visibility = View.VISIBLE
            }

            // perform the append on UI thread to avoid full reload
            activity?.runOnUiThread {
                // append with animated insertion instead of replacing whole dataset
                hotSellingDisplayed.addAll(nextBatch)
                hotSellingAdapter.appendItems(nextBatch)
                hotSellingProgress.visibility = View.GONE
                // increase RecyclerView height to accommodate newly appended rows so items are visible at bottom
                try {
                    if (hotSellingItemHeightPx > 0) {
                        val columns = 2
                        val rowsAdded = (nextBatch.size + columns - 1) / columns
                        val lp = hotSellingRv.layoutParams
                        lp.height = (lp.height + rowsAdded * hotSellingItemHeightPx)
                        hotSellingRv.layoutParams = lp
                    }
                } catch (_: Exception) {}
                // update load-more text and clickability
                hotSellingLoadMore.visibility = View.VISIBLE
                if (hotSellingDisplayed.size < total) {
                    hotSellingLoadMore.text = "加载更多"
                    hotSellingLoadMore.isClickable = true
                    hotSellingLoadMore.setTextColor(resources.getColor(R.color.red, null))
                } else {
                    hotSellingLoadMore.text = "暂无更多"
                    hotSellingLoadMore.isClickable = false
                    hotSellingLoadMore.setTextColor(resources.getColor(R.color.gray_light, null))
                }
                try {
                    // scroll to the newly inserted start so user sees appended items
                    hotSellingRv.post {
                        try {
                            hotSellingRv.smoothScrollToPosition(nextStart)
                        } catch (_: Exception) {}
                    }
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {
            activity?.runOnUiThread {
                hotSellingProgress.visibility = View.GONE
                hotSellingLoadMore.visibility = View.VISIBLE
            }
        }
    }

    private fun switchRankingTab(tab: RankingTab) {
        if (currentRankingTab == tab) return
        currentRankingTab = tab
        updateTabVisualState()
        updateRankingDisplay()
    }

    private fun updateTabVisualState() {
        // Reset all tabs to unselected state
        rankTabSales.setBackgroundResource(R.drawable.pill_unselected)
        rankTabSales.setTextColor(resources.getColor(R.color.gray_light, null))
        rankTabReview.setBackgroundResource(R.drawable.pill_unselected)
        rankTabReview.setTextColor(resources.getColor(R.color.gray_light, null))
        rankTabNew.setBackgroundResource(R.drawable.pill_unselected)
        rankTabNew.setTextColor(resources.getColor(R.color.gray_light, null))

        // Set current tab to selected state
        when (currentRankingTab) {
            RankingTab.SALES -> {
                rankTabSales.setBackgroundResource(R.drawable.pill_selected)
                rankTabSales.setTextColor(resources.getColor(R.color.red, null))
            }
            RankingTab.REVIEW -> {
                rankTabReview.setBackgroundResource(R.drawable.pill_selected)
                rankTabReview.setTextColor(resources.getColor(R.color.red, null))
            }
            RankingTab.NEW -> {
                rankTabNew.setBackgroundResource(R.drawable.pill_selected)
                rankTabNew.setTextColor(resources.getColor(R.color.red, null))
            }
        }
    }

    private fun updateRankingDisplay() {
        if (!rankingLoaded) return
        val items = when (currentRankingTab) {
            RankingTab.SALES -> salesTop
            RankingTab.REVIEW -> reviewTop
            RankingTab.NEW -> newTop
        }
        rankingAdapter.updateItems(items)
    }

    private fun openProductDetail(productId: Long) {
        try {
            if (productId <= 0L) return
            val intent = Intent(context, ProductDetailActivity::class.java)
            intent.putExtra("productId", productId)
            // when opened from home lists, hide the shop panel in detail page
            intent.putExtra("hideShopPanel", true)
            startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun calculateDisplayPrice(product: com.tiktok.android_app.model.MallProduct): String {
        return try {
            if (!product.skus.isNullOrEmpty()) {
                "¥${product.skus[0].price}"
            } else {
                "¥${product.basePrice}"
            }
        } catch (e: Exception) {
            "¥${product.basePrice}"
        }
    }
}