package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.RankListAdapter
import com.tiktok.android_app.model.ProductPageResponse
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.model.ApiResponse
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class RankListActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var loadingContainer: View
    private lateinit var loadMoreContainer: View
    private lateinit var noMoreText: View
    private lateinit var emptyContainer: View
    private lateinit var btnBack: View
    private lateinit var btnRefresh: View

    private lateinit var adapter: RankListAdapter
    private var currentPage: Int = 1
    private val pageSize: Int = 10
    private var isLoading: Boolean = false
    private var hasMoreData: Boolean = true
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_rank_list)

        // 设置状态栏图标为黑色
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        val decorView = window.decorView
        val systemUiVisibility = decorView.systemUiVisibility
        decorView.systemUiVisibility = systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        initViews()
        setupRecyclerView()
        setupClickListeners()
        loadRankList(refresh = true)
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.recyclerView)
        loadingContainer = findViewById(R.id.loadingContainer)
        loadMoreContainer = findViewById(R.id.loadMoreContainer)
        noMoreText = findViewById(R.id.noMoreText)
        emptyContainer = findViewById(R.id.emptyContainer)
        btnBack = findViewById(R.id.btnBack)
        btnRefresh = findViewById(R.id.btnRefresh)
    }

    private fun setupRecyclerView() {
        adapter = RankListAdapter(mutableListOf()) { product ->
            // 点击商品跳转到详情页
            val intent = Intent(this, ProductDetailActivity::class.java)
            intent.putExtra("productId", product.id)
            startActivity(intent)
        }

        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        // 设置滚动监听实现分页加载
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val layoutManager = recyclerView.layoutManager as LinearLayoutManager
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val firstVisibleItemPosition = layoutManager.findFirstVisibleItemPosition()

                if (!isLoading && hasMoreData) {
                    if ((visibleItemCount + firstVisibleItemPosition) >= totalItemCount - 3
                        && firstVisibleItemPosition >= 0) {
                        loadRankList(refresh = false)
                    }
                }
            }
        })
    }

    private fun setupClickListeners() {
        btnBack.setOnClickListener {
            finish()
        }

        btnRefresh.setOnClickListener {
            loadRankList(refresh = true)
        }
    }

    private fun loadRankList(refresh: Boolean) {
        if (isLoading) return

        if (refresh) {
            currentPage = 1
            hasMoreData = true
            loadingContainer.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
            emptyContainer.visibility = View.GONE
            noMoreText.visibility = View.GONE
            adapter.setShowFooter(false)
        } else {
            loadMoreContainer.visibility = View.VISIBLE
        }

        isLoading = true

        val mallApi = ApiClient.createService(MallApi::class.java)
        mallApi.getProducts(
            page = currentPage,
            pageSize = pageSize,
            sort = "sales",
            order = "desc"
        ).enqueue(object : Callback<ApiResponse<ProductPageResponse>> {
            override fun onResponse(
                call: Call<ApiResponse<ProductPageResponse>>,
                response: Response<ApiResponse<ProductPageResponse>>
            ) {
                isLoading = false
                loadingContainer.visibility = View.GONE
                loadMoreContainer.visibility = View.GONE

                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    if (body.code == 200 && body.data != null) {
                        val products = body.data.products

                        if (refresh) {
                            if (products.isEmpty()) {
                                emptyContainer.visibility = View.VISIBLE
                                recyclerView.visibility = View.GONE
                            } else {
                                adapter.clearItems()
                                adapter.addItems(products)
                                recyclerView.visibility = View.VISIBLE
                            }
                        } else {
                            adapter.addItems(products)
                        }

                        // 判断是否还有更多数据
                        hasMoreData = body.data.hasNextPage
                        adapter.setShowFooter(!hasMoreData && adapter.itemCount > 0)

                        currentPage++
                    } else {
                        showError(body.message ?: "加载失败")
                    }
                } else {
                    showError("加载失败，请重试")
                }
            }

            override fun onFailure(
                call: Call<ApiResponse<com.tiktok.android_app.model.ProductPageResponse>>,
                t: Throwable
            ) {
                isLoading = false
                loadingContainer.visibility = View.GONE
                loadMoreContainer.visibility = View.GONE
                showError("网络错误，请重试")
            }
        })
    }

    private fun showError(message: String) {
        mainHandler.post {
            UnifiedToast.showErrorCenter(this, message, ColorTheme.DARK_TRANSPARENT)
        }
    }
}
