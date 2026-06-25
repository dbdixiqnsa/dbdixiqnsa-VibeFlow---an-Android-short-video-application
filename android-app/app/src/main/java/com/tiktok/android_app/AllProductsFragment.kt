package com.tiktok.android_app

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
// ScrollView removed from layout; no longer needed
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapters.StoreProductAdapter
import com.tiktok.android_app.model.ProductItem
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.ApiClient
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class AllProductsFragment : Fragment() {

    private lateinit var storeHeader: LinearLayout
    private var sortingTabsContainer: LinearLayout? = null
    // ScrollView removed from layout; keep placeholder methods no-op
    private lateinit var productsRv: RecyclerView
    private lateinit var productsLoadingProgress: ProgressBar

    private lateinit var adapter: StoreProductAdapter
    private val items = ArrayList<ProductItem>()
    private var loading = false
    private var hasMore = true
    private val pageSize = 6
    private var pageIndex = 1
    private var currentSort: String = "comprehensive"

    private val api by lazy { ApiClient.createService(MallApi::class.java) }

    /**
     * Perform a fuzzy search for products by title within this store and show results in the list.
     * This performs a best-effort client-side filter by requesting a sufficiently large page
     * of products and matching titles case-insensitively.
     */
    fun performSearch(query: String) {
        try {
            val q = query.trim()
            if (q.isEmpty()) return
            val sid = (activity as? StoreActivity)?.storeId ?: 0L
            // request a large pool and filter client-side
            api.getProducts(page = 1, pageSize = 200, storeId = if (sid > 0) sid else null)
                .enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                    override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                        try {
                            val list = response.body()?.data?.products ?: emptyList()
                            val lowered = q.lowercase()
                            val filtered = list.filter { p ->
                                try { (p.title ?: "").lowercase().contains(lowered) } catch (_: Exception) { false }
                            }.map { p ->
                                ProductItem(p.id, p.title ?: "", calculateDisplayPrice(p), p.coverImage ?: p.images?.firstOrNull() ?: "", p.sales, p.createdAt)
                            }
                            activity?.runOnUiThread {
                                adapter.updateItems(filtered)
                                productsLoadingProgress.visibility = View.GONE
                                productsRv.visibility = View.VISIBLE
                            }
                            // disable pagination while showing search results
                            hasMore = false
                        } catch (_: Exception) {
                            activity?.runOnUiThread {
                                productsLoadingProgress.visibility = View.GONE
                            }
                        }
                    }
                    override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {
                        activity?.runOnUiThread {
                            productsLoadingProgress.visibility = View.GONE
                        }
                    }
                })
        } catch (_: Exception) {}
    }

    // Public API: reset to default listing (clear any search results and reload)
    fun resetToDefault() {
        try {
            activity?.runOnUiThread {
                pageIndex = 1
                hasMore = true
                adapter.updateItems(emptyList())
                productsLoadingProgress.visibility = View.VISIBLE
                productsRv.visibility = View.GONE
            }
            loadNextPage()
        } catch (_: Exception) {}
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_all_products, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initializeViews(view)
        setupRecyclerView()
        setupScrollView()
        setupSortingTabs(view)
        loadAllProductsForStore()
    }

    private fun initializeViews(view: View) {
        storeHeader = view.findViewById(R.id.storeHeader)
        sortingTabsContainer = view.findViewById(R.id.sortingTabsContainer)
        productsRv = view.findViewById(R.id.storeProductsRv)
        productsLoadingProgress = view.findViewById(R.id.productsLoadingProgress)

        // Show header (sorting tabs shown only if present)
        storeHeader.visibility = View.VISIBLE
        sortingTabsContainer?.visibility = View.VISIBLE
        try {
            // populate real store info from intent extras
            val storeName = activity?.intent?.getStringExtra("storeName") ?: ""
            val storeLogoUrl = activity?.intent?.getStringExtra("storeLogoUrl") ?: ""
            val storeDesc = activity?.intent?.getStringExtra("storeDescription") ?: ""
            val storeSalesTextView = view.findViewById<TextView>(R.id.storeHeaderSales)
            val storeNameTextView = view.findViewById<TextView>(R.id.storeHeaderName)
            val storeLogo = view.findViewById<android.widget.ImageView>(R.id.storeHeaderLogo)

            if (storeName.isNotBlank()) storeNameTextView.text = storeName
            if (storeDesc.isNotBlank()) {
                val descView = view.findViewById<TextView>(R.id.storeHeaderDesc)
                descView.text = storeDesc
            }
            if (!storeLogoUrl.isNullOrBlank()) {
                com.tiktok.android_app.utils.ImageLoader.loadCircleImageOptimized(requireContext(), storeLogoUrl, storeLogo)
            }

            // calculate total sales for this store by summing product.sales (best-effort)
            try {
                val storeId = (activity as? StoreActivity)?.storeId ?: 0L
                if (storeId > 0L) {
                    api.getProducts(page = 1, pageSize = 200, storeId = storeId)
                        .enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                            override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                                try {
                                    val list = response.body()?.data?.products ?: emptyList()
                                    var totalSales: Long = 0L
                                    for (p in list) {
                                        try { totalSales += p.sales ?: 0L } catch (_: Exception) {}
                                    }
                                    activity?.runOnUiThread {
                                        try { storeSalesTextView.text = "总销量：$totalSales" } catch (_: Exception) {}
                                    }
                                } catch (_: Exception) {}
                            }
                            override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {}
                        })
                }
            } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    private fun setupRecyclerView() {
        productsRv.layoutManager = LinearLayoutManager(context)
        adapter = StoreProductAdapter(items) { item ->
            try {
                val intent = android.content.Intent(activity, ProductDetailActivity::class.java)
                intent.putExtra("productId", item.id)
                intent.putExtra("hideShopPanel", true)
                startActivity(intent)
            } catch (_: Exception) {}
        }
        productsRv.adapter = adapter

        // Setup infinite scroll
        productsRv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val lm = recyclerView.layoutManager as LinearLayoutManager
                val total = lm.itemCount
                val last = lm.findLastVisibleItemPosition()
                if (!loading && hasMore && last >= total - 2) {
                    loadNextPage()
                }
            }
        })

        // Ensure RecyclerView handles its own scrolling
        productsRv.isNestedScrollingEnabled = false
        productsRv.setOnTouchListener { v, _ ->
            v.parent?.requestDisallowInterceptTouchEvent(true)
            false
        }
    }

    private fun setupScrollView() {
        // No-op: products ScrollView removed from layout; RecyclerView scrolls independently now
    }

    private fun setupSortingTabs(view: View) {
        val tabComp = view.findViewById<TextView>(R.id.tab_comprehensive)
        val tabSales = view.findViewById<TextView>(R.id.tab_sales)
        val tabNew = view.findViewById<TextView>(R.id.tab_new)

        // Default selection: comprehensive
        updateTabSelection(tabComp, tabSales, tabNew, tabComp)

        tabComp.setOnClickListener {
            currentSort = "comprehensive"
            updateTabSelection(tabComp, tabSales, tabNew, tabComp)
            applySortAndReset()
        }
        tabSales.setOnClickListener {
            currentSort = "sales"
            updateTabSelection(tabComp, tabSales, tabNew, tabSales)
            applySortAndReset()
        }
        tabNew.setOnClickListener {
            currentSort = "new"
            updateTabSelection(tabComp, tabSales, tabNew, tabNew)
            applySortAndReset()
        }
    }

    private fun updateTabSelection(tabComp: TextView, tabSales: TextView, tabNew: TextView, selected: TextView) {
        tabComp.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
        tabSales.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
        tabNew.setTextColor(resources.getColor(com.tiktok.android_app.R.color.gray_light))
        selected.setTextColor(resources.getColor(com.tiktok.android_app.R.color.red))
    }

    private fun loadAllProductsForStore() {
        pageIndex = 1
        hasMore = true
        runOnUiThread {
            adapter.updateItems(emptyList())
            productsLoadingProgress.visibility = View.VISIBLE
            productsRv.visibility = View.GONE
        }
        loadNextPage()
    }

    private fun loadNextPage() {
        if (loading || !hasMore) return
        loading = true
        runOnUiThread { productsLoadingProgress.visibility = View.VISIBLE }

        try {
            val call = api.getProducts(page = pageIndex, pageSize = pageSize, sort = currentSort, order = "desc", storeId = if ((activity as? StoreActivity)?.storeId ?: 0 > 0) (activity as? StoreActivity)?.storeId else null)
            call.enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                    try {
                        val body = response.body()?.data
                        val list = body?.products ?: emptyList()
                        val added = mutableListOf<ProductItem>()
                        for (p in list) {
                            try {
                                val id = p.id
                                val title = p.title ?: ""
                                val displayPrice = calculateDisplayPrice(p)
                                val img = p.coverImage ?: p.images?.firstOrNull() ?: ""
                                val sales = p.sales
                                val createdAt = p.createdAt
                                if (id > 0) {
                                    added.add(ProductItem(id, title, displayPrice, img, sales, createdAt))
                                }
                            } catch (_: Exception) {}
                        }
                        runOnUiThread {
                            try {
                                android.util.Log.d("AllProducts", "loadNextPage onResponse pageIndex=$pageIndex added=${added.size} currentAdapterCount=${adapter.itemCount}")
                                if (pageIndex == 1) {
                                    adapter.updateItems(added)
                                    productsLoadingProgress.visibility = View.GONE
                                    productsRv.visibility = View.VISIBLE
                                } else {
                                    if (added.isNotEmpty()) {
                                        adapter.appendItems(added)
                                    } else {
                                        android.util.Log.d("AllProducts", "No new items to append for page $pageIndex")
                                    }
                                }
                                android.util.Log.d("AllProducts", "after update adapterCount=${adapter.itemCount}")
                            } catch (_: Exception) {}
                        }
                        hasMore = body?.hasNextPage ?: false
                        android.util.Log.d("AllProducts", "hasMore=$hasMore (before increment), current pageIndex=$pageIndex")
                        if (hasMore) pageIndex += 1
                    } catch (_: Exception) {}
                    finally {
                        loading = false
                    }
                }
                override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {
                    loading = false
                    runOnUiThread {
                        productsLoadingProgress.visibility = View.GONE
                        productsRv.visibility = View.VISIBLE
                    }
                }
            })
        } catch (e: Exception) {
            loading = false
            runOnUiThread {
                productsLoadingProgress.visibility = View.GONE
                productsRv.visibility = View.VISIBLE
            }
        }
    }

    private fun applySortAndReset() {
        loadAllProductsForStore()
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

    private fun runOnUiThread(action: () -> Unit) {
        activity?.runOnUiThread(action)
    }
}