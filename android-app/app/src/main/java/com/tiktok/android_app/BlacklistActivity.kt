package com.tiktok.android_app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import android.text.Editable
import android.text.TextWatcher
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.BlacklistAdapter
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.SearchUserInfo
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.UnifiedToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 黑名单页面
 * 显示用户拉黑的好友列表，支持搜索和解除拉黑
 */
class BlacklistActivity : AppCompatActivity() {

    private lateinit var etSearchField: EditText
    private lateinit var btnSearchActionField: TextView
    private lateinit var searchWrapperField: LinearLayout
    private var immField: InputMethodManager? = null

    private lateinit var rvBlacklist: RecyclerView
    private lateinit var adapterField: BlacklistAdapter
    private lateinit var tvEmpty: TextView
    private lateinit var tvSearchEmpty: TextView
    private lateinit var tvSearchCount: TextView
    private lateinit var progressBar: ProgressBar

    private var currentKeyword: String = ""
    private var isLoadingField: Boolean = false
    private var searchJobField: Job? = null
    private var originalListMarginTop: Int = 0

    companion object {
        private const val SEARCH_COUNT_MARGIN_TOP = 16 // dp，搜索计数显示时额外增加的间距
    }

    private val userApi by lazy { ApiClient.createService(UserApiService::class.java) }

    // 动画搜索框
    private fun animateSearch(show: Boolean) {
        val btn = btnSearchActionField
        val searchWrapper = searchWrapperField

        btn.animate().cancel()

        val buttonWidth = if (btn.width > 0) btn.width else dpToPx(48)
        val spacing = dpToPx(8)
        val targetMargin = buttonWidth + spacing

        val params = searchWrapper.layoutParams as? FrameLayout.LayoutParams ?: return
        val currentMargin = params.marginEnd

        val marginAnimator = ValueAnimator.ofInt(currentMargin, if (show) targetMargin else 0)
        marginAnimator.duration = 300
        marginAnimator.interpolator = DecelerateInterpolator()
        marginAnimator.addUpdateListener { animator ->
            val m = animator.animatedValue as Int
            params.marginEnd = m
            searchWrapper.layoutParams = params
        }

        val slideOffset = dpToPx(0).toFloat()

        val startBoth = {
            marginAnimator.start()

            if (show) {
                btn.visibility = View.VISIBLE
                btn.alpha = 0f
                btn.translationX = (buttonWidth + slideOffset)
                btn.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(300)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                btn.animate()
                    .translationX((buttonWidth + slideOffset))
                    .alpha(0f)
                    .setDuration(220)
                    .setInterpolator(DecelerateInterpolator())
                    .withEndAction {
                        btn.visibility = View.GONE
                        btn.translationX = 0f
                        btn.alpha = 1f
                    }
                    .start()
            }
        }

        if (btn.width <= 0) {
            btn.post { startBoth() }
        } else {
            startBoth()
        }
    }

    private fun dpToPx(dp: Int): Int {
        val density = resources.displayMetrics.density
        return (dp * density + 0.5f).toInt()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_blacklist)

        // 初始化 API client
        ApiClient.init(this)

        // 初始化视图
        initViews()

        // 加载黑名单列表
        loadBlacklist()
    }

    private fun initViews() {
        // 返回按钮
        val btnBack = findViewById<ImageView>(R.id.btnBackBlacklist)
        btnBack.setOnClickListener {
            finish()
        }

        // 搜索相关视图
        val etSearch = findViewById<EditText>(R.id.etSearch)
        val btnSearchAction = findViewById<TextView>(R.id.btnSearchAction)
        val searchWrapper = findViewById<LinearLayout>(R.id.searchInputWrapper)
        val tvEmpty = findViewById<TextView>(R.id.tvEmpty)
        val tvSearchEmpty = findViewById<TextView>(R.id.tvSearchEmpty)
        val tvSearchCount = findViewById<TextView>(R.id.tvSearchCount)
        val progressBar = findViewById<ProgressBar>(R.id.progressBar)

        this.etSearchField = etSearch
        this.btnSearchActionField = btnSearchAction
        this.searchWrapperField = searchWrapper
        this.tvEmpty = tvEmpty
        this.tvSearchEmpty = tvSearchEmpty
        this.tvSearchCount = tvSearchCount
        this.progressBar = progressBar
        this.immField = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

        // RecyclerView 初始化
        rvBlacklist = findViewById<RecyclerView>(R.id.rvBlacklist)
        val layoutManager = LinearLayoutManager(this)
        rvBlacklist.layoutManager = layoutManager

        // 记录原始 marginTop
        val lp = rvBlacklist.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        originalListMarginTop = lp?.topMargin ?: dpToPx(140)

        adapterField = BlacklistAdapter(
            this,
            mutableListOf(),
            onUnblockClick = { user, pos ->
                unblockUser(user, pos)
            },
            onItemClick = { user ->
                openUserProfile(user)
            }
        )
        rvBlacklist.adapter = adapterField

        // 点击输入框，仅弹出键盘
        etSearch.setOnClickListener {
            etSearch.requestFocus()
            immField?.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)
        }

        // 文本变化自动搜索 + 防抖
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                val keyword = s?.toString()?.trim() ?: ""
                currentKeyword = keyword
                adapterField.setKeyword(keyword)

                // 取消上一次搜索任务，实现防抖
                searchJobField?.cancel()

                if (keyword.isBlank()) {
                    tvSearchCount.visibility = View.GONE
                    tvSearchEmpty.visibility = View.GONE
                    updateRecyclerViewMarginForSearchCount(false)
                    // 空关键词回到完整黑名单列表
                    loadBlacklist()
                    return
                }

                searchJobField = CoroutineScope(Dispatchers.Main).launch {
                    delay(300) // 300ms 防抖
                    searchBlacklist(keyword)
                }
            }
        })

        // 设置搜索框初始状态
        btnSearchAction.visibility = View.GONE
        val initialLp = searchWrapper.layoutParams as? android.widget.LinearLayout.LayoutParams
        if (initialLp != null) {
            initialLp.width = 0
            initialLp.weight = 1f
            searchWrapper.layoutParams = initialLp
        }
    }

    private fun loadBlacklist() {
        if (isLoadingField) return
        isLoadingField = true

        showLoading(true)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApi.getBlacklist()
                withContext(Dispatchers.Main) {
                    isLoadingField = false
                    showLoading(false)
                    if (response.isSuccessful) {
                        val list = response.body()?.data ?: emptyList()
                        adapterField.clearAndSet(list)
                        updateEmptyState(list.isEmpty(), false)
                    } else {
                        UnifiedToast.showCenter(this@BlacklistActivity, "获取黑名单失败: ${response.code()}", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isLoadingField = false
                    showLoading(false)
                    android.util.Log.e("Blacklist", "load blacklist error", e)
                    UnifiedToast.showCenter(this@BlacklistActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun searchBlacklist(keyword: String) {
        if (isLoadingField) return
        isLoadingField = true

        showLoading(true)
        tvSearchCount.visibility = View.GONE

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApi.searchBlacklist(keyword)
                withContext(Dispatchers.Main) {
                    isLoadingField = false
                    showLoading(false)
                    if (response.isSuccessful) {
                        val list = response.body()?.data ?: emptyList()
                        adapterField.clearAndSet(list)

                        if (list.isNotEmpty()) {
                            tvSearchCount.text = "找到 ${list.size} 个匹配用户"
                            tvSearchCount.visibility = View.VISIBLE
                            updateRecyclerViewMarginForSearchCount(true)
                        }

                        updateEmptyState(list.isEmpty(), true)
                    } else {
                        UnifiedToast.showCenter(this@BlacklistActivity, "搜索失败: ${response.code()}", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isLoadingField = false
                    showLoading(false)
                    android.util.Log.e("Blacklist", "search blacklist error", e)
                    UnifiedToast.showCenter(this@BlacklistActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun unblockUser(user: SearchUserInfo, position: Int) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApi.removeFromBlacklist(user.userId)
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        UnifiedToast.showCenter(this@BlacklistActivity, "已解除拉黑", ColorTheme.DARK_TRANSPARENT)
                        adapterField.removeAt(position)

                        // 如果有搜索关键词，更新搜索结果数量
                        if (currentKeyword.isNotEmpty() && adapterField.itemCount > 0) {
                            tvSearchCount.text = "找到 ${adapterField.itemCount} 个匹配用户"
                            updateRecyclerViewMarginForSearchCount(true)
                        } else if (currentKeyword.isNotEmpty()) {
                            updateEmptyState(true, true)
                            updateRecyclerViewMarginForSearchCount(false)
                        } else {
                            updateEmptyState(adapterField.itemCount == 0, false)
                            updateRecyclerViewMarginForSearchCount(false)
                        }
                    } else {
                        UnifiedToast.showCenter(this@BlacklistActivity, "解除拉黑失败: ${response.code()}", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    android.util.Log.e("Blacklist", "unblock error", e)
                    UnifiedToast.showCenter(this@BlacklistActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun openUserProfile(user: SearchUserInfo) {
        try {
            val intent = Intent(this, UserProfileActivity::class.java).apply {
                putExtra("userId", user.userId)
                putExtra("username", user.username)
                putExtra("nickname", user.nickname ?: "")
                putExtra("avatar", user.avatar ?: "")
                putExtra("signature", user.signature ?: "")
                putExtra("followerCount", user.followerCount)
                putExtra("followCount", user.followCount)
                putExtra("backgroundCover", "")
            }
            startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("Blacklist", "open profile failed", e)
        }
    }

    private fun updateRecyclerViewMarginForSearchCount(showSearchCount: Boolean) {
        val lp = rvBlacklist.layoutParams as? android.view.ViewGroup.MarginLayoutParams ?: return
        lp.topMargin = if (showSearchCount) {
            originalListMarginTop + dpToPx(SEARCH_COUNT_MARGIN_TOP)
        } else {
            originalListMarginTop
        }
        rvBlacklist.layoutParams = lp
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun updateEmptyState(isEmpty: Boolean, isSearchMode: Boolean) {
        if (isEmpty) {
            if (isSearchMode) {
                tvEmpty.visibility = View.GONE
                tvSearchEmpty.visibility = View.VISIBLE
            } else {
                tvEmpty.visibility = View.VISIBLE
                tvSearchEmpty.visibility = View.GONE
            }
            rvBlacklist.visibility = View.GONE
        } else {
            tvEmpty.visibility = View.GONE
            tvSearchEmpty.visibility = View.GONE
            rvBlacklist.visibility = View.VISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        // 刷新黑名单列表
        if (currentKeyword.isEmpty()) {
            loadBlacklist()
        }
    }

    override fun onBackPressed() {
        val etSearch = etSearchField
        val searchWrapper = searchWrapperField
        val btnSearchAction = btnSearchActionField
        val imm = immField

        if (etSearch.hasFocus()) {
            etSearch.clearFocus()
            imm?.hideSoftInputFromWindow(etSearch.windowToken, 0)
            searchWrapper.setBackgroundResource(R.drawable.bg_search_input_blacklist)
            // 清空搜索
            etSearch.text.clear()
            currentKeyword = ""
            adapterField.setKeyword("")
            updateRecyclerViewMarginForSearchCount(false)
            loadBlacklist()
            return
        }

        // 返回前清空搜索状态
        try {
            etSearch.text.clear()
            rvBlacklist.visibility = View.GONE
            tvSearchEmpty.visibility = View.GONE
            adapterField.clearAndSet(emptyList())
            adapterField.setKeyword("")
        } catch (_: Exception) {}
        super.onBackPressed()
    }
}
