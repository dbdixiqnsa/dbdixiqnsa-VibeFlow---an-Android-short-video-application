package com.tiktok.android_app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.FriendAdapter
import com.tiktok.android_app.network.ApiResponse
import com.tiktok.android_app.network.FriendDto
import com.tiktok.android_app.network.FriendsResponse
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.UnifiedToast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 好友列表页面
 * 显示所有好友（关注+互关+黑名单），按拼音首字母排序，支持右侧快速滚动
 */
class FriendsActivity : AppCompatActivity() {

    private lateinit var etSearch: EditText
    private lateinit var btnClear: ImageView
    private lateinit var searchRow: FrameLayout
    private lateinit var tvSearchCount: TextView
    private lateinit var rvFriends: RecyclerView
    private lateinit var sideIndex: SideIndexView
    private lateinit var emptyView: LinearLayout
    private lateinit var tvEmpty: TextView
    private lateinit var tvSearchEmpty: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvCurrentLetter: TextView
    private var imm: InputMethodManager? = null

    private lateinit var adapter: FriendAdapter
    private var allFriends: List<FriendDto> = emptyList()
    private var currentKeyword: String = ""
    private var searchJob: Job? = null

    private val userApi by lazy { ApiClient.createService(UserApiService::class.java) }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 300L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_friends)

        // 初始化 API client
        ApiClient.init(this)

        initViews()
        loadFriends()
    }

    private fun initViews() {
        // 返回按钮
        findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            finish()
        }

        // 搜索相关
        etSearch = findViewById(R.id.etSearch)
        btnClear = findViewById(R.id.btnClear)
        searchRow = findViewById(R.id.searchRow)
        tvSearchCount = findViewById(R.id.tvSearchCount)
        imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

        // RecyclerView
        rvFriends = findViewById(R.id.rvFriends)
        rvFriends.layoutManager = LinearLayoutManager(this)
        adapter = FriendAdapter(this, mutableListOf()) { friend ->
            openUserProfile(friend)
        }
        rvFriends.adapter = adapter

        // 右侧字母索引
        sideIndex = findViewById(R.id.sideIndex)

        // 空状态
        emptyView = findViewById(R.id.emptyView)
        tvEmpty = findViewById(R.id.tvEmpty)
        tvSearchEmpty = findViewById(R.id.tvSearchEmpty)

        // 加载中
        progressBar = findViewById(R.id.progressBar)

        // 字母提示
        tvCurrentLetter = findViewById(R.id.tvCurrentLetter)

        // 清除按钮
        btnClear.setOnClickListener {
            etSearch.text.clear()
            currentKeyword = ""
            adapter.setKeyword("")
            updateEmptyState(allFriends.isEmpty(), false)
        }

        // 搜索框
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val keyword = s?.toString()?.trim() ?: ""
                btnClear.visibility = if (keyword.isNotEmpty()) View.VISIBLE else View.GONE

                // 取消上一次搜索
                searchJob?.cancel()

                if (keyword.isBlank()) {
                    tvSearchCount.visibility = View.GONE
                    tvSearchEmpty.visibility = View.GONE
                    adapter.clearAndSet(allFriends)
                    updateEmptyState(allFriends.isEmpty(), false)
                    return
                }

                // 防抖搜索
                searchJob = lifecycleScope.launch(Dispatchers.Main) {
                    delay(SEARCH_DEBOUNCE_MS)
                    searchFriends(keyword)
                }
            }
        })

        // 点击输入框弹出键盘
        etSearch.setOnClickListener {
            etSearch.requestFocus()
            imm?.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun loadFriends() {
        showLoading(true)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val response = userApi.getFriends()
                withContext(Dispatchers.Main) {
                    showLoading(false)
                    if (response.isSuccessful) {
                        val body = response.body()
                        if (body?.code == 200 && body.data != null) {
                            allFriends = body.data.friends
                            adapter.clearAndSet(allFriends)
                            updateEmptyState(allFriends.isEmpty(), false)
                            setupSideIndex()
                        } else {
                            UnifiedToast.showCenter(this@FriendsActivity, body?.message ?: "获取好友列表失败", ColorTheme.DARK_TRANSPARENT)
                        }
                    } else {
                        UnifiedToast.showCenter(this@FriendsActivity, "获取好友列表失败: ${response.code()}", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showLoading(false)
                    android.util.Log.e("FriendsActivity", "load friends error", e)
                    UnifiedToast.showCenter(this@FriendsActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun searchFriends(keyword: String) {
        currentKeyword = keyword
        adapter.setKeyword(keyword)

        if (keyword.isBlank()) {
            adapter.clearAndSet(allFriends)
            updateEmptyState(allFriends.isEmpty(), false)
            return
        }

        val filtered = allFriends.filter { friend ->
            val name = friend.nickname ?: friend.username
            name.contains(keyword, ignoreCase = true) ||
                    friend.username.contains(keyword, ignoreCase = true)
        }

        adapter.clearAndSet(filtered)

        if (filtered.isEmpty()) {
            tvSearchCount.text = "找到 0 个匹配好友"
            tvSearchCount.visibility = View.VISIBLE
            tvSearchEmpty.visibility = View.VISIBLE
            emptyView.visibility = View.GONE
        } else {
            tvSearchCount.text = "找到 ${filtered.size} 个匹配好友"
            tvSearchCount.visibility = View.VISIBLE
            tvSearchEmpty.visibility = View.GONE
            emptyView.visibility = View.GONE
        }
    }

    private fun setupSideIndex() {
        val sections = adapter.sectionData
        val positions = getSectionPositions()

        if (sections.isEmpty()) {
            sideIndex.visibility = View.GONE
            return
        }

        sideIndex.visibility = View.VISIBLE
        sideIndex.setSections(sections, positions)
        sideIndex.setOnSectionTouchListener { index, letter ->
            // 显示当前触摸的字母
            tvCurrentLetter.text = letter
            tvCurrentLetter.visibility = View.VISIBLE
            tvCurrentLetter.postDelayed({
                tvCurrentLetter.visibility = View.GONE
            }, 500)

            // 滚动到对应位置
            val position = adapter.getPositionForSection(index)
            if (position >= 0) {
                (rvFriends.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(position, 0)
            }
        }
    }

    private fun getSectionPositions(): IntArray {
        return adapter.sectionPositions
    }

    private fun updateEmptyState(isEmpty: Boolean, isSearchMode: Boolean) {
        if (isEmpty) {
            if (isSearchMode) {
                emptyView.visibility = View.GONE
                tvSearchEmpty.visibility = View.VISIBLE
            } else {
                emptyView.visibility = View.VISIBLE
                tvSearchEmpty.visibility = View.GONE
            }
            rvFriends.visibility = View.GONE
        } else {
            emptyView.visibility = View.GONE
            tvSearchEmpty.visibility = View.GONE
            rvFriends.visibility = View.VISIBLE
        }
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun openUserProfile(friend: FriendDto) {
        try {
            val intent = Intent(this, UserProfileActivity::class.java).apply {
                putExtra("userId", friend.userId)
                putExtra("username", friend.username)
                putExtra("nickname", friend.nickname ?: "")
                putExtra("avatar", friend.avatar ?: "")
            }
            startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("FriendsActivity", "open user profile failed", e)
        }
    }

    override fun onBackPressed() {
        // 如果搜索框有内容，先清空
        if (etSearch.text.isNotEmpty()) {
            etSearch.text.clear()
            currentKeyword = ""
            adapter.setKeyword("")
            tvSearchCount.visibility = View.GONE
            tvSearchEmpty.visibility = View.GONE
            adapter.clearAndSet(allFriends)
            updateEmptyState(allFriends.isEmpty(), false)
            return
        }

        // 如果键盘打开，先关闭
        if (etSearch.hasFocus()) {
            etSearch.clearFocus()
            imm?.hideSoftInputFromWindow(etSearch.windowToken, 0)
            return
        }

        super.onBackPressed()
    }
}
