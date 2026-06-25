package com.tiktok.android_app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.gridlayout.widget.GridLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.SearchResultAdapter
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.HotSearchResponse
import com.tiktok.android_app.network.RecommendApiService
import com.tiktok.android_app.network.SearchVideosResponse
import com.tiktok.android_app.network.VideoItem
import com.tiktok.android_app.VideoPlayActivity
import kotlinx.coroutines.launch
import retrofit2.Response

class SearchActivity : AppCompatActivity() {

    private lateinit var apiService: RecommendApiService
    private lateinit var searchResultAdapter: SearchResultAdapter

    private lateinit var etSearch: EditText
    private lateinit var btnBack: ImageView
    private lateinit var btnSearch: ImageView
    private lateinit var rvSearchResults: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyContainer: LinearLayout
    private lateinit var hotSearchContainer: ScrollView
    private lateinit var searchHistorySection: LinearLayout
    private lateinit var divider: View
    private lateinit var hotSearchGrid: GridLayout
    private lateinit var searchHistoryGrid: GridLayout
    private lateinit var btnClearHistory: ImageView

    private var currentPage = 1
    private val pageSize = 20
    private var currentKeyword = ""
    private var isLoading = false
    private var searchResults = mutableListOf<VideoItem>()

    companion object {
        private const val PREFS_NAME = "search_prefs"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val MAX_HISTORY_SIZE = 10
        const val EXTRA_KEYWORD = "extra_keyword"

        fun newIntent(context: Context, keyword: String): Intent {
            return Intent(context, SearchActivity::class.java).apply {
                putExtra(EXTRA_KEYWORD, keyword)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)

        apiService = ApiClient.createRecommendService(RecommendApiService::class.java)

        initViews()
        setupRecyclerView()
        setupListeners()

        // 处理外部传入的搜索关键词（无需加载搜索历史和热门搜索）
        val externalKeyword = intent.getStringExtra(EXTRA_KEYWORD)
        if (!externalKeyword.isNullOrBlank()) {
            etSearch.setText(externalKeyword)
            performSearch()
        } else {
            // 默认显示最近搜索和热门搜索
            loadSearchHistoryAndHotSearch()
        }
    }

    private fun loadSearchHistoryAndHotSearch() {
        // 默认显示热门搜索容器
        showHotSearchView()

        // 显示搜索历史
        val history = getSearchHistory()
        if (history.isNotEmpty()) {
            searchHistorySection.visibility = View.VISIBLE
            displaySearchHistory(history)
        } else {
            searchHistorySection.visibility = View.GONE
        }

        // 显示热门搜索
        loadHotSearches()
    }

    private fun initViews() {
        etSearch = findViewById(R.id.etSearch)
        btnBack = findViewById(R.id.btnBack)
        btnSearch = findViewById(R.id.btnSearch)
        rvSearchResults = findViewById(R.id.rvSearchResults)
        progressBar = findViewById(R.id.progressBar)
        emptyContainer = findViewById(R.id.emptyContainer)
        hotSearchContainer = findViewById(R.id.hotSearchContainer)
        searchHistorySection = findViewById(R.id.searchHistorySection)
        divider = findViewById(R.id.divider)
        hotSearchGrid = findViewById(R.id.hotSearchGrid)
        searchHistoryGrid = findViewById(R.id.searchHistoryGrid)
        btnClearHistory = findViewById(R.id.btnClearHistory)

        // 显示搜索栏自动获得焦点
        etSearch.requestFocus()
    }

    private fun setupRecyclerView() {
        searchResultAdapter = SearchResultAdapter { videoItem ->
            // 点击视频跳转到播放页面
            val intent = VideoPlayActivity.newIntent(this, searchResults, searchResults.indexOf(videoItem), false)
            startActivity(intent)
        }

        rvSearchResults.apply {
            layoutManager = GridLayoutManager(this@SearchActivity, 2)
            adapter = searchResultAdapter
        }
    }

    private fun setupListeners() {
        // 返回按钮
        btnBack.setOnClickListener {
            finish()
        }

        // 搜索按钮点击
        btnSearch.setOnClickListener {
            performSearch()
        }

        // 搜索框回车搜索
        etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch()
                true
            } else {
                false
            }
        }

        // 搜索框文字变化监听
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val text = s?.toString()?.trim() ?: ""
                if (text.isEmpty()) {
                    // 显示搜索历史或热门搜索
                    showSearchHistory()
                }
            }
        })

        // 清除历史按钮
        btnClearHistory.setOnClickListener {
            clearSearchHistory()
            searchHistoryGrid.removeAllViews()
        }
    }

    private fun performSearch() {
        val keyword = etSearch.text?.toString()?.trim() ?: ""
        if (keyword.isEmpty()) {
            Toast.makeText(this, "请输入搜索关键词", Toast.LENGTH_SHORT).show()
            return
        }

        // 保存搜索历史
        saveSearchHistory(keyword)

        currentKeyword = keyword
        currentPage = 1
        searchVideos(keyword, currentPage)
    }

    private fun getUserId(): Long {
        val prefs = getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
        return prefs.getLong("user_id", 0L)
    }

    private fun searchVideos(keyword: String, page: Int) {
        if (isLoading) return
        isLoading = true

        progressBar.visibility = View.VISIBLE
        emptyContainer.visibility = View.GONE
        hotSearchContainer.visibility = View.GONE

        val userId = getUserId()

        lifecycleScope.launch {
            try {
                val response: Response<SearchVideosResponse> = apiService.searchVideos(
                    keyword = keyword,
                    page = page,
                    pageSize = pageSize,
                    userId = if (userId > 0) userId else null
                )

                progressBar.visibility = View.GONE

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null) {
                        val searchData = body.data
                        if (searchData.list.isEmpty()) {
                            showEmpty()
                        } else {
                            // 将 SearchVideoItem 转换为 VideoItem
                            searchResults.clear()
                            searchResults.addAll(searchData.list.map { searchItem ->
                                VideoItem(
                                    videoId = searchItem.id,
                                    title = searchItem.title,
                                    description = searchItem.description,
                                    cover = searchItem.cover,
                                    videoUrl = searchItem.videoUrl,
                                    duration = searchItem.duration,
                                    viewCount = searchItem.viewCount,
                                    likeCount = searchItem.likeCount,
                                    commentCount = searchItem.commentCount,
                                    shareCount = searchItem.shareCount,
                                    favoriteCount = 0,
                                    createdAt = searchItem.createdAt,
                                    tags = searchItem.tags,
                                    userId = searchItem.userId,
                                    username = searchItem.userName,
                                    nickname = searchItem.userName,
                                    avatar = searchItem.userAvatar
                                )
                            })
                            showSearchResults(searchResults)
                        }
                    } else {
                        Toast.makeText(this@SearchActivity, body?.message ?: "搜索失败", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(this@SearchActivity, "搜索失败: ${response.code()}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                progressBar.visibility = View.GONE
                Toast.makeText(this@SearchActivity, "网络错误: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isLoading = false
            }
        }
    }

    private fun loadHotSearches() {
        lifecycleScope.launch {
            try {
                val response: Response<HotSearchResponse> = apiService.getHotSearches()
                if (response.isSuccessful) {
                    val body = response.body()
                    if (body?.code == 200 && body.data != null) {
                        displayHotSearches(body.data.keywords)
                    }
                }
            } catch (e: Exception) {
                // 静默失败，使用默认热门搜索
                val defaultHotSearches = listOf("美食", "搞笑", "音乐", "舞蹈", "健身", "游戏", "科技", "时尚", "旅行", "宠物")
                displayHotSearches(defaultHotSearches)
            }
        }
    }

    private fun displayHotSearches(keywords: List<String>) {
        hotSearchGrid.removeAllViews()

        // 计算每个标签的宽度（屏幕宽度的一半减去边距）
        val screenWidth = resources.displayMetrics.widthPixels
        val tagWidth = (screenWidth - 32.dpToPx() - 16.dpToPx()) / 2 // 减去padding和间距

        keywords.forEach { keyword ->
            val tagView = createSearchTag(keyword, true)
            val params = GridLayout.LayoutParams().apply {
                width = tagWidth
                height = LinearLayout.LayoutParams.WRAP_CONTENT
                setMargins(0, 8.dpToPx(), 8.dpToPx(), 0)
            }
            tagView.layoutParams = params
            tagView.setOnClickListener {
                etSearch.setText(keyword)
                performSearch()
            }
            hotSearchGrid.addView(tagView)
        }
    }

    private fun showHotSearchView() {
        rvSearchResults.visibility = View.GONE
        emptyContainer.visibility = View.GONE
        hotSearchContainer.visibility = View.VISIBLE
        divider.visibility = View.GONE
    }

    private fun showSearchHistory() {
        rvSearchResults.visibility = View.GONE
        emptyContainer.visibility = View.GONE
        hotSearchContainer.visibility = View.VISIBLE

        // 重新加载最近搜索和热门搜索
        loadSearchHistoryAndHotSearch()
    }

    private fun displaySearchHistory(history: List<String>) {
        searchHistoryGrid.removeAllViews()

        val screenWidth = resources.displayMetrics.widthPixels
        val tagWidth = (screenWidth - 32.dpToPx() - 16.dpToPx()) / 2

        history.forEach { keyword ->
            val tagView = createSearchTag(keyword, false)
            val params = GridLayout.LayoutParams().apply {
                width = tagWidth
                height = LinearLayout.LayoutParams.WRAP_CONTENT
                setMargins(0, 8.dpToPx(), 8.dpToPx(), 0)
            }
            tagView.layoutParams = params
            tagView.setOnClickListener {
                etSearch.setText(keyword)
                performSearch()
            }
            searchHistoryGrid.addView(tagView)
        }
    }

    private fun createSearchTag(text: String, isHotSearch: Boolean): TextView {
        return TextView(this).apply {
            this.text = text
            setPadding(24.dpToPx(), 12.dpToPx(), 24.dpToPx(), 12.dpToPx())
            setTextColor(if (isHotSearch) 0xFFFF4444.toInt() else 0xFFCCCCCC.toInt())
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            background = if (isHotSearch) {
                resources.getDrawable(R.drawable.bg_hot_search_tag, theme)
            } else {
                resources.getDrawable(R.drawable.bg_search_history_tag, theme)
            }
        }
    }

    private fun showEmpty() {
        rvSearchResults.visibility = View.GONE
        emptyContainer.visibility = View.VISIBLE
    }

    private fun showSearchResults(videos: List<VideoItem>) {
        rvSearchResults.visibility = View.VISIBLE
        emptyContainer.visibility = View.GONE
        divider.visibility = View.VISIBLE
        searchResultAdapter.submitList(videos.toList())
    }

    // SharedPreferences 方法
    private fun getSearchHistory(): List<String> {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val historyStr = prefs.getString(KEY_SEARCH_HISTORY, "") ?: ""
        if (historyStr.isEmpty()) return emptyList()
        return historyStr.split("|").filter { it.isNotEmpty() }
    }

    private fun saveSearchHistory(keyword: String) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val history = getSearchHistory().toMutableList()

        // 如果已存在，先移除
        history.remove(keyword)

        // 添加到最前面
        history.add(0, keyword)

        // 限制最多10条
        val limitedHistory = history.take(MAX_HISTORY_SIZE)

        // 保存
        prefs.edit().putString(KEY_SEARCH_HISTORY, limitedHistory.joinToString("|")).apply()
    }

    private fun clearSearchHistory() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_SEARCH_HISTORY).apply()
    }

    private fun Int.dpToPx(): Int {
        return (this * resources.displayMetrics.density).toInt()
    }
}
