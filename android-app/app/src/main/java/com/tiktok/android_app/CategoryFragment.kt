package com.tiktok.android_app

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapters.CategoryAdapter
import com.tiktok.android_app.adapters.CategoryProductAdapter
import com.tiktok.android_app.model.CategoryItem
import com.tiktok.android_app.model.ProductItem
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.ApiClient
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import android.util.Log
import kotlin.math.roundToLong

class CategoryFragment : Fragment() {

    private lateinit var storeHeader: LinearLayout
    private var sortingTabsContainer: LinearLayout? = null
    // ScrollView removed from layout; left intentionally (no field)
    private lateinit var categoriesRv: RecyclerView
    private lateinit var categoryProductsRv: RecyclerView
    private lateinit var categoryProductsLoading: ProgressBar

    private lateinit var categoryAdapter: CategoryAdapter
    private lateinit var categoryProductAdapter: CategoryProductAdapter
    private var categoriesLoaded: Boolean = false
    private var categories = mutableListOf<CategoryItem>()

    // Store initial category to auto-select after categories loaded
    private var initialCategoryId: Long? = null
    private var initialCategoryType: String? = null

    private val api by lazy { ApiClient.createService(MallApi::class.java) }

    // Method to set initial category for auto-selection
    fun setInitialCategory(categoryId: Long, categoryType: String?) {
        initialCategoryId = categoryId
        initialCategoryType = categoryType
        // If categories already loaded, try to select immediately
        if (categoriesLoaded && categories.isNotEmpty()) {
            selectCategoryById(categoryId, categoryType)
        }
    }

    // Helper to robustly parse IDs that may be Number (Double/Int) or String ("1" or "1.0")
    private fun parseIdAny(v: Any?): Long? {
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

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_category, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initializeViews(view)
        setupRecyclerViews()
        loadStoreCategories()
    }

    private fun initializeViews(view: View) {
        storeHeader = view.findViewById(R.id.storeHeader)
        sortingTabsContainer = view.findViewById(R.id.sortingTabsContainer)
        categoriesRv = view.findViewById(R.id.storeCategoriesRv)
        categoryProductsRv = view.findViewById(R.id.storeCategoryProductsRv)
        categoryProductsLoading = view.findViewById(R.id.categoryProductsLoading)

        // Show header (sorting tabs shown only if present)
        storeHeader.visibility = View.VISIBLE
        sortingTabsContainer?.visibility = View.VISIBLE
        try {
            // populate real store info from intent extras (mirror AllProductsFragment)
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
                val sid = (activity as? StoreActivity)?.storeId ?: 0L
                if (sid > 0L) {
                    api.getProducts(page = 1, pageSize = 200, storeId = sid)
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

    private fun setupRecyclerViews() {
        // Setup categories sidebar
        categoriesRv.layoutManager = LinearLayoutManager(context)
        categoryAdapter = CategoryAdapter(emptyList())
        categoriesRv.adapter = categoryAdapter

        // Setup category products
        categoryProductsRv.layoutManager = LinearLayoutManager(context)
        categoryProductAdapter = CategoryProductAdapter(emptyList()) { item ->
            try {
                val intent = android.content.Intent(activity, ProductDetailActivity::class.java)
                intent.putExtra("productId", item.id)
                intent.putExtra("hideShopPanel", true)
                startActivity(intent)
            } catch (_: Exception) {}
        }
        categoryProductsRv.adapter = categoryProductAdapter

        // Setup category selection callback
        categoryAdapter.onCategorySelected = { category ->
            loadProductsByCategory(category)
        }

        // Ensure RecyclerViews handle their own scrolling
        categoriesRv.isNestedScrollingEnabled = false
        categoryProductsRv.isNestedScrollingEnabled = false

        categoriesRv.setOnTouchListener { v, _ ->
            v.parent?.requestDisallowInterceptTouchEvent(true)
            false
        }

        categoryProductsRv.setOnTouchListener { v, _ ->
            v.parent?.requestDisallowInterceptTouchEvent(true)
            false
        }
    }

    private fun setupScrollView() {
        // No-op: ScrollView removed from layout; RecyclerViews scroll independently now
    }

    private fun loadStoreCategories() {
        if (categoriesLoaded) return

        try {
            val storeId = (activity as? StoreActivity)?.storeId ?: 0L

            // If we have a storeId, call getCategoriesByStoreId directly.
            // The backend already combines system categories (type=admin) and store custom categories (type=store)
            // with system categories first, then store categories.
            if (storeId > 0L) {
                api.getCategoriesByStore(storeId).enqueue(object : Callback<Map<String, Any>> {
                    override fun onResponse(call: Call<Map<String, Any>>, response: Response<Map<String, Any>>) {
                        try {
                            val data = response.body()?.get("data") as? List<*>
                            Log.d("CategoryFragment", "getCategoriesByStore response size=${data?.size ?: 0}")

                            if (data != null) {
                                val mappedCategories = data.mapNotNull { item ->
                                try {
                                    val m = item as? Map<*, *>
                                    val id = parseIdAny(m?.get("categoryId") ?: m?.get("id")) ?: 0L
                                    val name = m?.get("name")?.toString() ?: ""
                                                val productCount = (m?.get("productCount") as? Number)?.toInt() ?: 0
                                        // Determine type: if it came from system categories (assignedSystemMapped), type is "admin"
                                        // Otherwise it's a store custom category with type "store"
                                        val type = m?.get("type")?.toString()?.lowercase() ?: "store"

                                        if (id > 0 && name.isNotBlank() && productCount > 0) {
                                            CategoryItem(id, name, type, productCount)
                                        } else null
                                                        } catch (_: Exception) { null }
                                                    }

                                val validCategories = mappedCategories.filter { it.productCount > 0 }
                                Log.d("CategoryFragment", "mappedCategories size=${validCategories.size}")

                                                    categories.clear()
                                categories.addAll(validCategories)
                                                    activity?.runOnUiThread {
                                                        categoryAdapter.updateItems(categories)
                                                        categoriesLoaded = true
                                                        if (categories.isNotEmpty()) {
                                        // Save to local variables to avoid smart cast issues with mutable properties
                                        val categoryId = initialCategoryId
                                        if (categoryId != null && categoryId > 0) {
                                            selectCategoryById(categoryId, initialCategoryType)
                                                            } else {
                                                                loadProductsByCategory(categories[0])
                                                            }
                                                        }
                                                    }
                                                        } else {
                                                activity?.runOnUiThread {
                                                    categoriesLoaded = true
                                    categoryAdapter.updateItems(emptyList())
                                            }
                                        }
                        } catch (e: Exception) {
                            Log.e("CategoryFragment", "Error parsing categories", e)
                            activity?.runOnUiThread {
                                categoriesLoaded = true
                                categoryAdapter.updateItems(categories)
                            }
                        }
                    }

                    override fun onFailure(call: Call<Map<String, Any>>, t: Throwable) {
                        Log.e("CategoryFragment", "Failed to load categories", t)
                                activity?.runOnUiThread {
                                    categoriesLoaded = true
                                    categoryAdapter.updateItems(categories)
                                }
                    }
                })
            } else {
                // No storeId: load all categories (fallback to existing behavior)
                api.getCategories(storeId = null).enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.Category>>> {
                    override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.Category>>>, response: Response<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.Category>>>) {
                        try {
                            val categoryList = response.body()?.data ?: emptyList()
                            val mappedCategories = categoryList.map { cat ->
                                CategoryItem(cat.id, cat.name ?: "", cat.type ?: "store", cat.productCount?.toInt() ?: 0)
                            }
                            categories.clear()
                            categories.addAll(mappedCategories.filter { it.productCount > 0 })
                            activity?.runOnUiThread {
                                categoryAdapter.updateItems(categories)
                                categoriesLoaded = true
                                if (categories.isNotEmpty()) {
                                    // Save to local variables to avoid smart cast issues with mutable properties
                                    val categoryId = initialCategoryId
                                    if (categoryId != null && categoryId > 0) {
                                        selectCategoryById(categoryId, initialCategoryType)
                                    } else {
                                        loadProductsByCategory(categories[0])
                                    }
                                }
                            }
                        } catch (_: Exception) {
                            activity?.runOnUiThread {
                                categoriesLoaded = true
                                categoryAdapter.updateItems(categories)
                            }
                        }
                    }
                    override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<List<com.tiktok.android_app.model.Category>>>, t: Throwable) {
                        activity?.runOnUiThread {
                            categoriesLoaded = true
                            categoryAdapter.updateItems(categories)
                        }
                    }
                })
            }
        } catch (_: Exception) {
            categoriesLoaded = true
            activity?.runOnUiThread {
                categoryAdapter.updateItems(categories)
            }
        }
    }

    private fun loadProductsByCategory(category: CategoryItem) {
        activity?.runOnUiThread {
            categoryProductAdapter.updateItems(emptyList())
            categoryProductsLoading.visibility = View.VISIBLE
        }

        try {
            api.getProducts(page = 1, pageSize = 50, sort = "comprehensive", order = "desc", categoryId = category.id, categoryType = category.type, storeId = if ((activity as? StoreActivity)?.storeId ?: 0 > 0) (activity as? StoreActivity)?.storeId else null)
                .enqueue(object : Callback<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>> {
                    override fun onResponse(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, response: Response<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>) {
                        try {
                            val list = response.body()?.data?.products ?: emptyList()
                            val mapped = list.map { p ->
                                ProductItem(p.id, p.title ?: "", calculateDisplayPrice(p), p.coverImage ?: p.images?.firstOrNull() ?: "", p.sales, p.createdAt)
                            }
                            activity?.runOnUiThread {
                                categoryProductAdapter.updateItems(mapped)
                                categoryProductsLoading.visibility = View.GONE
                            }
                        } catch (_: Exception) {
                            activity?.runOnUiThread {
                                categoryProductsLoading.visibility = View.GONE
                            }
                        }
                    }
                    override fun onFailure(call: Call<com.tiktok.android_app.model.ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>, t: Throwable) {
                        activity?.runOnUiThread {
                            categoryProductsLoading.visibility = View.GONE
                        }
                    }
                })
        } catch (_: Exception) {
            activity?.runOnUiThread {
                categoryProductsLoading.visibility = View.GONE
            }
        }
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

    // Select category by ID and type, and load its products
    private fun selectCategoryById(categoryId: Long?, categoryType: String?) {
        if (categoryId == null || categoryId <= 0L) return

        val targetCategory = categories.find { cat ->
            cat.id == categoryId && (categoryType == null || cat.type == categoryType || (cat.type == "store" && categoryType == "store") || (cat.type == "admin" && categoryType == "admin"))
        }

        if (targetCategory != null) {
            categoryAdapter.setSelectedCategory(targetCategory)
            loadProductsByCategory(targetCategory)
        } else {
            // If exact match not found, try to find any category with matching ID
            val anyMatch = categories.find { it.id == categoryId }
            if (anyMatch != null) {
                categoryAdapter.setSelectedCategory(anyMatch)
                loadProductsByCategory(anyMatch)
            }
        }
    }
}