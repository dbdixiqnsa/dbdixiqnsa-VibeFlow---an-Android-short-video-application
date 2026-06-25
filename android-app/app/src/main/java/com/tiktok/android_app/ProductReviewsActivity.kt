package com.tiktok.android_app

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.bumptech.glide.Glide
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.MallApi
import com.tiktok.android_app.network.ReviewItem
import retrofit2.Call
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 商品评价列表页面
 */
class ProductReviewsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PRODUCT_ID = "productId"
        const val EXTRA_PRODUCT_TITLE = "productTitle"
        private const val PAGE_SIZE = 10
    }

    private lateinit var btnBack: View
    private lateinit var tvTitle: TextView
    private lateinit var tvReviewCount: TextView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var recyclerView: RecyclerView
    private lateinit var loadMoreLayout: View
    private lateinit var emptyLayout: View

    private val api by lazy { ApiClient.createService(MallApi::class.java) }
    private var productId: Long = 0
    private var productTitle: String = ""
    private var currentPage = 1
    private var isLoading = false
    private var hasMore = true
    private val reviewList = mutableListOf<ReviewItem>()
    private lateinit var adapter: ReviewAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_product_reviews)

        // 设置状态栏图标为黑色
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        productId = intent.getLongExtra(EXTRA_PRODUCT_ID, 0)
        productTitle = intent.getStringExtra(EXTRA_PRODUCT_TITLE) ?: "商品评价"

        initViews()
        setupRecyclerView()
        loadReviews()
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        tvTitle = findViewById(R.id.tvTitle)
        tvReviewCount = findViewById(R.id.tvReviewCount)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        recyclerView = findViewById(R.id.recyclerView)
        loadMoreLayout = findViewById(R.id.loadMoreLayout)
        emptyLayout = findViewById(R.id.emptyLayout)

        // 固定标题为"商品评价"
        tvTitle.text = "商品评价"

        btnBack.setOnClickListener {
            finish()
        }

        swipeRefresh.setOnRefreshListener {
            refreshReviews()
        }
    }

    private fun setupRecyclerView() {
        adapter = ReviewAdapter(reviewList)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        // 监听滚动到底部
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val layoutManager = recyclerView.layoutManager as LinearLayoutManager
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val firstVisibleItemPosition = layoutManager.findFirstVisibleItemPosition()

                if (!isLoading && hasMore) {
                    if ((visibleItemCount + firstVisibleItemPosition) >= totalItemCount
                        && firstVisibleItemPosition >= 0) {
                        loadMoreReviews()
                    }
                }
            }
        })
    }

    private fun loadReviews() {
        if (isLoading) return
        isLoading = true
        currentPage = 1

        val call = api.getProductReviews(productId, currentPage, PAGE_SIZE)
        call.enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                isLoading = false
                swipeRefresh.isRefreshing = false

                if (response.isSuccessful) {
                    val body = response.body()
                    val data = body?.get("data") as? Map<String, Any>
                    val reviews = data?.get("reviews") as? List<Map<String, Any>>
                    val total = (data?.get("total") as? Number)?.toLong() ?: 0L
                    hasMore = data?.get("hasMore") as? Boolean ?: false

                    // 更新评价数量
                    tvReviewCount.text = "$total 条评价"

                    // 转换数据
                    reviewList.clear()
                    reviews?.forEach { review ->
                        reviewList.add(ReviewItem(
                            id = (review["id"] as? Number)?.toLong() ?: 0L,
                            userId = (review["userId"] as? Number)?.toLong() ?: 0L,
                            nickname = review["nickname"] as? String ?: "匿名用户",
                            avatar = review["avatar"] as? String,
                            rating = (review["rating"] as? Number)?.toInt(),
                            content = review["content"] as? String ?: "",
                            isRepeatCustomer = review["isRepeatCustomer"] as? Boolean ?: false,
                            createdAt = review["createdAt"] as? String ?: ""
                        ))
                    }

                    adapter.notifyDataSetChanged()

                    // 显示空状态
                    if (reviewList.isEmpty()) {
                        emptyLayout.visibility = View.VISIBLE
                        recyclerView.visibility = View.GONE
                    } else {
                        emptyLayout.visibility = View.GONE
                        recyclerView.visibility = View.VISIBLE
                    }
                }
            }

            override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                isLoading = false
                swipeRefresh.isRefreshing = false
                t.printStackTrace()
            }
        })
    }

    private fun refreshReviews() {
        currentPage = 1
        hasMore = true
        loadReviews()
    }

    private fun loadMoreReviews() {
        if (isLoading || !hasMore) return
        isLoading = true
        loadMoreLayout.visibility = View.VISIBLE

        val call = api.getProductReviews(productId, currentPage + 1, PAGE_SIZE)
        call.enqueue(object : retrofit2.Callback<Map<String, Any>> {
            override fun onResponse(call: retrofit2.Call<Map<String, Any>>, response: retrofit2.Response<Map<String, Any>>) {
                isLoading = false
                loadMoreLayout.visibility = View.GONE

                if (response.isSuccessful) {
                    val body = response.body()
                    val data = body?.get("data") as? Map<String, Any>
                    val reviews = data?.get("reviews") as? List<Map<String, Any>>
                    hasMore = data?.get("hasMore") as? Boolean ?: false

                    if (reviews != null && reviews.isNotEmpty()) {
                        currentPage++
                        reviews.forEach { review ->
                            reviewList.add(ReviewItem(
                                id = (review["id"] as? Number)?.toLong() ?: 0L,
                                userId = (review["userId"] as? Number)?.toLong() ?: 0L,
                                nickname = review["nickname"] as? String ?: "匿名用户",
                                avatar = review["avatar"] as? String,
                                rating = (review["rating"] as? Number)?.toInt(),
                                content = review["content"] as? String ?: "",
                                isRepeatCustomer = review["isRepeatCustomer"] as? Boolean ?: false,
                                createdAt = review["createdAt"] as? String ?: ""
                            ))
                        }
                        adapter.notifyDataSetChanged()
                    }
                }
            }

            override fun onFailure(call: retrofit2.Call<Map<String, Any>>, t: Throwable) {
                isLoading = false
                loadMoreLayout.visibility = View.GONE
                t.printStackTrace()
            }
        })
    }
}

/**
 * 评价列表适配器
 */
class ReviewAdapter(private val reviews: List<ReviewItem>) : RecyclerView.Adapter<ReviewAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val avatar: ImageView = view.findViewById(R.id.reviewAvatar)
        val name: TextView = view.findViewById(R.id.reviewName)
        val tag: TextView = view.findViewById(R.id.reviewTag)
        val ratingLayout: LinearLayout = view.findViewById(R.id.ratingLayout)
        val time: TextView = view.findViewById(R.id.reviewTime)
        val text: TextView = view.findViewById(R.id.reviewText)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_review_list, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val review = reviews[position]

        // 设置昵称（脱敏处理）
        holder.name.text = if (review.nickname.length > 2) {
            review.nickname[0] + "**" + review.nickname[review.nickname.length - 1]
        } else {
            review.nickname
        }

        // 设置评价内容
        holder.text.text = review.content

        // 设置回头客标签
        holder.tag.visibility = if (review.isRepeatCustomer) View.VISIBLE else View.GONE

        // 设置时间
        try {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())
            val outputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = inputFormat.parse(review.createdAt)
            holder.time.text = date?.let { outputFormat.format(it) } ?: review.createdAt
        } catch (e: Exception) {
            holder.time.text = review.createdAt
        }

        // 加载头像
        if (!review.avatar.isNullOrEmpty()) {
            Glide.with(holder.itemView.context)
                .load(review.avatar)
                .circleCrop()
                .placeholder(R.drawable.ic_default_avatar)
                .error(R.drawable.ic_default_avatar)
                .into(holder.avatar)
        } else {
            holder.avatar.setImageResource(R.drawable.ic_default_avatar)
        }

        // 设置评分星星
        val rating = review.rating ?: 0
        val stars = listOf(
            holder.ratingLayout.getChildAt(0) as ImageView,
            holder.ratingLayout.getChildAt(1) as ImageView,
            holder.ratingLayout.getChildAt(2) as ImageView,
            holder.ratingLayout.getChildAt(3) as ImageView,
            holder.ratingLayout.getChildAt(4) as ImageView
        )
        stars.forEachIndexed { index, star ->
            star.setImageResource(if (index < rating) R.drawable.ic_star_filled else R.drawable.ic_star_empty)
        }
    }

    override fun getItemCount(): Int = reviews.size
}
