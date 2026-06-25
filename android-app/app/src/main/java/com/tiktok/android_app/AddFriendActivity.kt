package com.tiktok.android_app

import android.content.Context
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.SimpleTarget
import com.bumptech.glide.request.transition.Transition
import com.tiktok.android_app.adapter.SearchUserAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.google.zxing.qrcode.encoder.QRCode
import com.tiktok.android_app.network.SearchUserInfo
import com.tiktok.android_app.network.UserApiService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tiktok.android_app.network.ApiResponse
import retrofit2.Response
import com.tiktok.android_app.network.ApiResponse as ApiRespAlias
import com.tiktok.android_app.network.UserProfileResponse
import com.tiktok.android_app.network.SearchUserInfo as SearchUserInfoModel
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme

/**
 * 搜索好友页面
 * 页面布局参考产品截图：顶部为标题栏 -> 搜索框 -> 二维码展示 -> 快捷入口 -> 通讯录发现区域
 */
class AddFriendActivity : AppCompatActivity() {
    companion object {
        // 扫码页面请求码
        private const val REQ_SCAN_QR = 0x1001
    }
    private lateinit var etSearchField: EditText
    private lateinit var btnSearchActionField: TextView
    private lateinit var belowContainerField: LinearLayout
    private lateinit var searchWrapperField: LinearLayout
    private var immField: InputMethodManager? = null
    // 列表与适配器作为类属性，避免在 lambda 中发生作用域未定义问题
    private lateinit var rvSearchField: RecyclerView
    private lateinit var adapterField: SearchUserAdapter
    private var currentPageField: Int = 0
    private val pageSizeField: Int = 10
    private var isLoadingField: Boolean = false
    private var isLastPageField: Boolean = false
    // 正在进行的关注/取消关注请求（用于防止重复点击）
    private val pendingFollowRequests: MutableSet<Long> = mutableSetOf()
    // 懒加载 API 客户端（确保在 onCreate 已调用 ApiClient.init）
    private val userApi by lazy { ApiClient.createService(UserApiService::class.java) }

    // 新实现：输入框通过 end margin 收缩（视觉缩短），按钮作为覆盖层从右侧滑入/滑出
    private fun animateSearch(show: Boolean) {
        val btn = btnSearchActionField
        val searchWrapper = searchWrapperField

        // 取消正在进行的动画，避免冲突
        btn.animate().cancel()

        // 直接使用按钮宽度 + spacing 作为目标 margin（不使用按比例比较）
        val buttonWidth = if (btn.width > 0) btn.width else dpToPx(48)
        // 输入框与按钮之间的可视间隔（减小以靠近按钮）
        val spacing = dpToPx(8)
        val targetMargin = buttonWidth + spacing

        // FrameLayout 下的 layoutParams，用于修改 marginEnd
        val params = searchWrapper.layoutParams as? android.widget.FrameLayout.LayoutParams
            ?: return
        val currentMargin = params.marginEnd

        // 动画：改变 marginEnd 来实现输入框视觉缩短
        val marginAnimator = ValueAnimator.ofInt(currentMargin, if (show) targetMargin else 0)
        marginAnimator.duration = 300
        marginAnimator.interpolator = DecelerateInterpolator()
        marginAnimator.addUpdateListener { animator ->
            val m = animator.animatedValue as Int
            params.marginEnd = m
            searchWrapper.layoutParams = params
        }

        // 减小按钮滑入起始偏移，使按钮离屏右侧距离更小（更靠近屏幕右侧）
        val slideOffset = dpToPx(0).toFloat()

        val startBoth = {
            // 启动 margin 动画
            marginAnimator.start()

            // 启动按钮滑入动画（若显示）或滑出动画（若隐藏）
            if (show) {
                btn.visibility = View.VISIBLE
                btn.alpha = 0f
                // 先把按钮偏移到右侧一定距离，保证从右侧划入的视觉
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

        // 如果按钮尚未测量完，post 到主线程等待测量以确保按钮动画距离准确
        if (btn.width <= 0) {
            btn.post { startBoth() }
        } else {
            startBoth()
        }
    }

    // dp 转 px 辅助函数
    private fun dpToPx(dp: Int): Int {
        val density = resources.displayMetrics.density
        return (dp * density + 0.5f).toInt()
    }
    override fun onResume() {
        super.onResume()
        // 如果当前有搜索结果，重新加载以同步关注状态
        if (rvSearchField.visibility == View.VISIBLE && adapterField.itemCount > 0) {
            val keyword = etSearchField.text.toString().trim()
            if (keyword.isNotEmpty()) {
                // 重新加载当前页面的搜索结果
                loadSearchPage(keyword, currentPageField)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_friend)

        // 初始化 API client（若尚未初始化）
        ApiClient.init(this)
        // userApi will be lazily created when needed

        // 加载当前用户信息
        loadCurrentUserInfo()

        // 返回按钮处理
        val btnBack = findViewById<ImageView>(R.id.btnBackAddFriend)
        btnBack.setOnClickListener {
            // 在退出前清理搜索状态：隐藏搜索列表、清空输入并重置适配器关键词
            try {
                val et = findViewById<EditText>(R.id.etSearch)
                et.text.clear()
                rvSearchField.visibility = View.GONE
                findViewById<TextView>(R.id.tvSearchEmpty).visibility = View.GONE
                adapterField.clearAndSet(emptyList())
                adapterField.setKeyword("")
            } catch (_: Exception) {}
            finish()
        }

        // 搜索相关交互：点击或获得焦点时隐藏下方内容并显示外侧搜索按钮
        val etSearch = findViewById<EditText>(R.id.etSearch)
        // 强制单行水平滚动，避免在动画期间文本换行/纵向排列
        etSearch.setSingleLine(true)
        etSearch.setHorizontallyScrolling(true)
        val btnSearchAction = findViewById<TextView>(R.id.btnSearchAction)
        val belowContainer = findViewById<LinearLayout>(R.id.belowSearchContainer)

        // 搜索结果 RecyclerView 初始化（使用类属性）
        rvSearchField = findViewById<RecyclerView>(R.id.rvSearchResults)
        val layoutManager = LinearLayoutManager(this)
        rvSearchField.layoutManager = layoutManager
        adapterField = SearchUserAdapter(this, mutableListOf(), onFollowClick = { user, pos ->
            // 乐观更新：立即在 UI 上切换状态，然后在后台发请求；失败则回滚并提示
            if (pendingFollowRequests.contains(user.userId)) return@SearchUserAdapter
            val oldState = user.isFollowed
            val newFollowState = !oldState
            // 立即更新 UI（乐观）
            adapterField.updateFollowStateAt(pos, newFollowState)
            // 标记为进行中，防止重复点击
            pendingFollowRequests.add(user.userId)

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val action = if (newFollowState) "follow" else "unfollow"
                    val resp = userApi.followUser(user.userId, com.tiktok.android_app.network.FollowRequest(action))
                    withContext(Dispatchers.Main) {
                        if (!resp.isSuccessful) {
                            // 回滚 UI
                            adapterField.updateFollowStateAt(pos, oldState)
                            UnifiedToast.showCenter(this@AddFriendActivity, "操作失败: ${resp.code()}", ColorTheme.DARK_TRANSPARENT)
                        }
                        // 成功则无需额外处理（已经乐观更新）
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        // 回滚 UI 并提示
                        adapterField.updateFollowStateAt(pos, oldState)
                        android.util.Log.e("AddFriend", "follow error", e)
                        UnifiedToast.showCenter(this@AddFriendActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                    }
                } finally {
                    withContext(Dispatchers.Main) {
                        pendingFollowRequests.remove(user.userId)
                    }
                }
            }
        }, onItemClick = { user ->
            // 点击搜索结果项：打开用户主页（传递已有字段以减少额外网络请求）
            try {
                val intent = Intent(this@AddFriendActivity, UserProfileActivity::class.java).apply {
                    putExtra("userId", user.userId)
                    putExtra("username", user.username)
                    putExtra("nickname", user.nickname ?: "")
                    putExtra("avatar", user.avatar ?: "")
                    putExtra("signature", user.signature ?: "")
                    putExtra("followerCount", user.followerCount)
                    putExtra("followCount", user.followCount)
                    // 后端搜索结果可能不包含 backgroundCover，先传空由目标页兜底默认图
                    putExtra("backgroundCover", "")
                }
                startActivity(intent)
            } catch (e: Exception) {
                android.util.Log.e("AddFriend", "open profile failed", e)
            }
        })
        rvSearchField.adapter = adapterField

        // 分页状态（使用类属性）
        currentPageField = 0
        isLoadingField = false
        isLastPageField = false

        // 滚动监听实现上拉加载更多
        rvSearchField.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                // 仅当列表可见时才响应上拉加载
                if (rvSearchField.visibility != View.VISIBLE) return
                if (dy <= 0) return
                val visibleItemCount = layoutManager.childCount
                val totalItemCount = layoutManager.itemCount
                val firstVisibleItemPosition = layoutManager.findFirstVisibleItemPosition()

                if (!isLoadingField && !isLastPageField) {
                    if (visibleItemCount + firstVisibleItemPosition >= totalItemCount - 2) {
                        // 触发加载下一页
                        loadSearchPage(etSearch.text.toString(), currentPageField + 1)
                    }
                }
            }
        })

        val searchWrapper = findViewById<LinearLayout>(R.id.searchInputWrapper)
        // 确保初始状态为展开：按钮为 GONE，输入框使用 weight=1 占满行
        btnSearchAction.visibility = View.GONE
        val initialLp = searchWrapper.layoutParams as? LinearLayout.LayoutParams
        if (initialLp != null) {
            initialLp.width = 0
            initialLp.weight = 1f
            searchWrapper.layoutParams = initialLp
        }
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

        // 将局部 view 赋值到类字段，供 animateSearch/onBackPressed 使用
        etSearchField = etSearch
        btnSearchActionField = btnSearchAction
        belowContainerField = belowContainer
        searchWrapperField = searchWrapper
        immField = imm

        // 绑定扫一扫快捷入口，点击进入扫码页面
        try {
            val llScanQuick = findViewById<LinearLayout>(R.id.llScanQuick)
            llScanQuick.setOnClickListener {
                try {
                    val intent = Intent(this@AddFriendActivity, ScanQrActivity::class.java)
                    startActivityForResult(intent, REQ_SCAN_QR)
                } catch (e: Exception) {
                    android.util.Log.e("AddFriend", "start ScanQrActivity failed", e)
                    UnifiedToast.showCenter(this@AddFriendActivity, "无法打开扫码页面", ColorTheme.DARK_TRANSPARENT)
                }
            }
        } catch (_: Exception) {}

        // 绑定我的好友快捷入口，点击进入好友页面
        try {
            val llMyFriends = findViewById<LinearLayout>(R.id.llMyFriends)
            llMyFriends.setOnClickListener {
                try {
                    val intent = Intent(this@AddFriendActivity, FriendsActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    android.util.Log.e("AddFriend", "start FriendsActivity failed", e)
                    UnifiedToast.showCenter(this@AddFriendActivity, "无法打开好友页面", ColorTheme.DARK_TRANSPARENT)
                }
            }
        } catch (_: Exception) {}

        // 绑定搜索框中的扫描图标，点击进入扫码页面
        try {
            val ivScanInSearch = findViewById<ImageView>(R.id.ivScanInSearch)
            ivScanInSearch.setOnClickListener {
                try {
                    val intent = Intent(this@AddFriendActivity, ScanQrActivity::class.java)
                    startActivityForResult(intent, REQ_SCAN_QR)
                } catch (e: Exception) {
                    android.util.Log.e("AddFriend", "start ScanQrActivity from search icon failed", e)
                    UnifiedToast.showCenter(this@AddFriendActivity, "无法打开扫码页面", ColorTheme.DARK_TRANSPARENT)
                }
            }
        } catch (_: Exception) {}

        // 绑定查看通讯录按钮，点击打开手机通讯录
        try {
            val btnViewContacts = findViewById<android.widget.Button>(R.id.btnViewContacts)
            btnViewContacts.setOnClickListener {
                openContacts()
            }
        } catch (_: Exception) {}

        // 绑定通讯录快捷入口图标，点击打开手机通讯录
        try {
            val llContactsShortcut = findViewById<LinearLayout>(R.id.llContactsShortcut)
            llContactsShortcut.setOnClickListener {
                openContacts()
            }
        } catch (_: Exception) {}

        // 绑定黑名单快捷入口，点击进入黑名单页面
        try {
            val llBlacklist = findViewById<LinearLayout>(R.id.llBlacklist)
            llBlacklist.setOnClickListener {
                try {
                    val intent = Intent(this@AddFriendActivity, BlacklistActivity::class.java)
                    startActivity(intent)
                } catch (e: Exception) {
                    android.util.Log.e("AddFriend", "start BlacklistActivity failed", e)
                    UnifiedToast.showCenter(this@AddFriendActivity, "无法打开黑名单页面", ColorTheme.DARK_TRANSPARENT)
                }
            }
        } catch (_: Exception) {}

        etSearch.setOnFocusChangeListener { v, hasFocus ->
            if (hasFocus) {
                // 获取焦点：隐藏下方内容，显示搜索按钮，设置红色边框，并播放动画
                belowContainer.visibility = View.GONE
                searchWrapper.setBackgroundResource(R.drawable.bg_search_input_focused)
                animateSearch(true)
            } else {
                // 失去焦点：如果输入为空则恢复下方内容与样式，并播放收回动画
                if (etSearch.text.isNullOrEmpty()) {
                    belowContainer.visibility = View.VISIBLE
                }
                searchWrapper.setBackgroundResource(R.drawable.bg_search_input)
                animateSearch(false)
            }
        }

        // 点击输入框也触发同样逻辑（兼容某些设备上 focus 行为不一致）
        etSearch.setOnClickListener {
            belowContainer.visibility = View.GONE
            etSearch.requestFocus()
            imm?.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)
            // 如果按钮尚不可见，触发动画显示
            if (btnSearchAction.visibility != View.VISIBLE) {
                animateSearch(true)
            }
        }

        // 搜索按钮点击：隐藏键盘并触发搜索（仅当输入不为空）
        btnSearchAction.setOnClickListener {
            // 隐藏键盘
            imm?.hideSoftInputFromWindow(etSearch.windowToken, 0)
            val keyword = etSearch.text.toString().trim()
            if (keyword.isBlank()) {
                UnifiedToast.showCenter(this@AddFriendActivity, "请输入搜索关键词", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }
            // 触发真实搜索请求并展示结果
            belowContainer.visibility = View.GONE
            rvSearchField.visibility = View.VISIBLE
            val tvEmpty = findViewById<TextView>(R.id.tvSearchEmpty)
            tvEmpty.visibility = View.GONE
            currentPageField = 0
            isLastPageField = false
            // 设置关键词以便适配器高亮
            adapterField.setKeyword(keyword)
            adapterField.clearAndSet(emptyList())
            loadSearchPage(keyword, 0)
        }
        
        // 回车不再触发搜索，搜索仅在点击按钮时进行

        // 加载指定页的搜索方法
        // end onCreate
    }

    // 将搜索逻辑移动为类方法，避免局部作用域解析问题
    private fun loadSearchPage(keyword: String, pageToLoad: Int) {
        if (keyword.isBlank()) return
        if (isLoadingField) return
        isLoadingField = true

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApi.searchUsers(keyword, pageToLoad, pageSizeField)
                withContext(Dispatchers.Main) {
                    isLoadingField = false
                    if (response.isSuccessful) {
                        val body = response.body()
                        val list = body?.data ?: emptyList()
                        val tvEmpty = findViewById<TextView>(R.id.tvSearchEmpty)
                        if (pageToLoad == 0) {
                            if (list.isEmpty()) {
                                // 首页为空：展示占位文本，隐藏列表
                                rvSearchField.visibility = View.GONE
                                tvEmpty.visibility = View.VISIBLE
                            } else {
                                tvEmpty.visibility = View.GONE
                                rvSearchField.visibility = View.VISIBLE
                                adapterField.clearAndSet(list)
                            }
                        } else {
                            // 非首页追加
                            if (list.isNotEmpty()) {
                                adapterField.appendData(list)
                            } else {
                                // 没有更多数据
                                isLastPageField = true
                            }
                        }
                        currentPageField = pageToLoad
                        if (list.size < pageSizeField) {
                            isLastPageField = true
                        }
                    } else {
                        // 请求失败，显示提示
                        UnifiedToast.showCenter(this@AddFriendActivity, "搜索失败: ${response.code()}", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isLoadingField = false
                    android.util.Log.e("AddFriend", "search error", e)
                    UnifiedToast.showCenter(this@AddFriendActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    override fun onBackPressed() {
        // 如果输入框聚焦，则先取消聚焦并恢复样式/显示下方内容；否则正常返回
        val etSearch = findViewById<EditText>(R.id.etSearch)
        val searchWrapper = findViewById<LinearLayout>(R.id.searchInputWrapper)
        val btnSearchAction = findViewById<TextView>(R.id.btnSearchAction)
        val belowContainer = findViewById<LinearLayout>(R.id.belowSearchContainer)
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

        if (etSearch.hasFocus()) {
            etSearch.clearFocus()
            imm?.hideSoftInputFromWindow(etSearch.windowToken, 0)
            // 恢复样式并播放收回动画
            belowContainer.visibility = View.VISIBLE
            searchWrapper.setBackgroundResource(R.drawable.bg_search_input)
            animateSearch(false)
            // 清空输入与隐藏搜索列表
            try {
                etSearch.text.clear()
                rvSearchField.visibility = View.GONE
                findViewById<TextView>(R.id.tvSearchEmpty).visibility = View.GONE
                adapterField.clearAndSet(emptyList())
                adapterField.setKeyword("")
            } catch (_: Exception) {}
            return
        }

        // 在真正返回/finish 前清理搜索状态（以免下次进入页面残留）
        try {
            etSearch.text.clear()
            rvSearchField.visibility = View.GONE
            findViewById<TextView>(R.id.tvSearchEmpty).visibility = View.GONE
            adapterField.clearAndSet(emptyList())
            adapterField.setKeyword("")
        } catch (_: Exception) {}
        super.onBackPressed()
    }

    /**
     * 加载当前用户信息并显示在二维码区域
     */
    private fun loadCurrentUserInfo() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApi.getUserProfile()
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val userProfile = response.body()?.data
                        if (userProfile != null) {
                            // 设置nickname
                            val nicknameTextView = findViewById<TextView>(R.id.tvUserNickname)
                            nicknameTextView.text = userProfile.nickname ?: "未设置昵称"

                            // 设置username
                            val usernameTextView = findViewById<TextView>(R.id.tvUserUsername)
                            usernameTextView.text = "账号: ${userProfile.username}"
                            
                            // 生成并显示二维码（使用 userId 作为唯一标识）
                            try {
                                val ivQr = findViewById<ImageView>(R.id.ivQrCode)
                                val qrContent = "app://user/${userProfile.userId}"
                                // 生成更大的二维码，充满200dp圆形背景
                                val qrBitmap = generateQrBitmap(qrContent, 200, forceVersion = true)
                                ivQr.setImageBitmap(qrBitmap)

                                // 设置点击监听器，点击二维码可以刷新
                                ivQr.setOnClickListener {
                                    refreshQrCode()
                                }
                            } catch (e: Exception) {
                                android.util.Log.e("AddFriend", "generate qr failed", e)
                            }
                        } else {
                            // 用户信息为空
                            android.util.Log.w("AddFriendActivity", "User profile data is null")
                        }
                    } else {
                        // 获取用户信息失败，使用默认文本
                        android.util.Log.e("AddFriendActivity", "Failed to load user profile: ${response.code()}")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    android.util.Log.e("AddFriendActivity", "Error loading user profile", e)
                }
            }
        }
    }

    /**
     * 刷新二维码 - 生成新的圆形二维码
     */
    private fun refreshQrCode() {
        try {
            val ivQr = findViewById<ImageView>(R.id.ivQrCode)
            // 使用时间戳作为唯一标识，每次刷新生成不同的二维码
            val timestamp = System.currentTimeMillis()
            val qrContent = "app://user/refresh/${timestamp}"
            // 强制使用版本4，确保和初始二维码样式完全一致
            val qrBitmap = generateQrBitmap(qrContent, 200, forceVersion = true)
            ivQr.setImageBitmap(qrBitmap)
        } catch (e: Exception) {
            android.util.Log.e("AddFriend", "refresh qr failed", e)
        }
    }

    /**
     * 根据文本生成圆形二维码 Bitmap
     * @param content 二维码文本内容
     * @param size 生成的二维码宽高（像素）
     * @param forceVersion 是否强制使用版本4（用于保持一致的样式）
     */
    private fun generateQrBitmap(content: String, size: Int, forceVersion: Boolean = false): Bitmap {
        return try {
            // 使用自定义方法生成圆形二维码
            val sizes = intArrayOf(size, size)
            val colors = intArrayOf(Color.BLACK, Color.WHITE)
            CreateQRCode(content, 0.0f, sizes, colors, 0, 2, 1, 0.8f, 0.95f, forceVersion)
        } catch (e: Exception) {
            // 如果自定义方法失败，回退到普通二维码
            android.util.Log.w("AddFriend", "Custom QR generation failed, using fallback", e)
            generateQrBitmapFallback(content, size, forceVersion)
        }
    }

    /**
     * 普通二维码生成方法（备用）
     */
    private fun generateQrBitmapFallback(content: String, size: Int, forceVersion: Boolean = false): Bitmap {
        val hints = hashMapOf<EncodeHintType, Any>()
        hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        // 使用版本4，平衡容量和稀疏度
        if (forceVersion) {
            hints[EncodeHintType.QR_VERSION] = 4
        }

        val bitMatrix: BitMatrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return bitmap
    }

    /**
     * 自定义圆形二维码生成
     * @param content 二维码内容
     * @param psRandom 圆形码点随机半径大小
     * @param sizes 二维码尺寸 [width, height]
     * @param colors 二维码颜色 [码点颜色, 背景颜色]
     * @param padding 边距
     * @param anchortype 定位点类型 2=圆形
     * @param contenttype 码点类型 1=圆形码点
     * @param ratio 定位点大小比例
     * @param contentratiod 码点缩放比例
     */
    private fun CreateQRCode(content: String, psRandom: Float, sizes: IntArray, colors: IntArray, padding: Int, anchortype: Int, contenttype: Int, ratio: Float, contentratiod: Float, forceVersion: Boolean = false): Bitmap {
        val outputWidth = sizes[0]
        val outputHeight = sizes[1]
        val qrColor = colors[0]
        val bgColor = colors[1]

        val hints = hashMapOf<EncodeHintType, Any>()
        hints[EncodeHintType.CHARACTER_SET] = "utf-8"
        hints[EncodeHintType.MARGIN] = 0
        // 使用版本4，平衡容量和稀疏度
        if (forceVersion) {
            hints[EncodeHintType.QR_VERSION] = 4
        }

        val qrCode = Encoder.encode(content, ErrorCorrectionLevel.H, hints)
        val matrix = qrCode.matrix
        val originalWidth = matrix.width
        val originalHeight = matrix.height

        var outputWidthAdjusted = Math.max(originalWidth, outputWidth)
        var outputHeightAdjusted = Math.max(originalHeight, outputHeight)

        val originalPadding = Math.min(outputWidthAdjusted / (originalWidth + 2), outputHeightAdjusted / (originalHeight + 2))
        val finalPadding = Math.max(padding, originalPadding)

        val cellWidth = Math.min((outputWidthAdjusted - finalPadding * 2) / originalWidth, (outputHeightAdjusted - finalPadding * 2) / originalHeight)

        val outputLeft = (outputWidthAdjusted - cellWidth * originalWidth) / 2
        val outputTop = (outputHeightAdjusted - cellWidth * originalHeight) / 2

        val cellMid = (cellWidth * 1.0f / 2)

        val paint = Paint()
        paint.color = qrColor
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = true

        val bitmap = Bitmap.createBitmap(outputWidthAdjusted, outputHeightAdjusted, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(bgColor)
        val canvas = Canvas(bitmap)

        val ignoreMatrix = BitMatrix(originalWidth, originalHeight)

        // 绘制圆形定位点
        if (anchortype == 2) {
            drawCircleAnchor(outputWidthAdjusted, outputHeightAdjusted, originalWidth, originalHeight, cellMid, paint, canvas, qrColor, ignoreMatrix, ratio)
        }

        val cellFour = cellWidth / 4

        // 绘制圆形码点
        for (y in 0 until originalHeight) {
            for (x in 0 until originalWidth) {
                if (matrix.get(x, y).toInt() == 1) {
                    // 跳过定位点区域
                    if ((x < 7 && y < 7) || (x >= originalWidth - 7 && y < 7) || (x < 7 && y >= originalHeight - 7)) {
                        continue
                    }

                    if (contenttype == 1) {
                        // 圆形码点
                        val outputY = outputTop + y * cellWidth + cellMid
                        val outputX = outputLeft + x * cellWidth + cellMid
                        val r = cellMid * contentratiod
                        canvas.drawCircle(outputX, outputY, r, paint)
                    } else {
                        // 方形码点（备用）
                        val outputY = outputTop + y * cellWidth + (1.0f - contentratiod) * cellWidth / 2
                        val outputX = outputLeft + x * cellWidth + (1.0f - contentratiod) * cellWidth / 2
                        canvas.drawRect(outputX, outputY, outputX + cellWidth * contentratiod, outputY + cellWidth * contentratiod, paint)
                    }
                }
            }
        }

        return bitmap
    }

    /**
     * 绘制圆形定位点
     */
    private fun drawCircleAnchor(outputWidth: Int, outputHeight: Int, originalWidth: Int, originalHeight: Int, cellMid: Float, paint: Paint, canvas: Canvas, qrColor: Int, ignoreMatrix: BitMatrix, ratio: Float) {
        val rightWidth = cellMid * 2 * originalWidth
        val rightHeight = cellMid * 2 * originalHeight
        val outputLeft = (outputWidth - rightWidth) / 2
        val outputTop = (outputHeight - rightHeight) / 2
        val outputRight = outputLeft + rightWidth
        val outputBottom = outputTop + rightHeight

        val circleP = 7 * cellMid
        val circleSmR = (3 * cellMid * ratio)

        val bigCirclePaint = Paint()
        bigCirclePaint.color = qrColor
        bigCirclePaint.style = Paint.Style.STROKE
        bigCirclePaint.isAntiAlias = true
        bigCirclePaint.strokeWidth = (cellMid * 2 * ratio)

        canvas.drawCircle(outputLeft + circleP, outputTop + circleP, circleSmR, paint)
        canvas.drawCircle(outputRight - circleP, outputTop + circleP, circleSmR, paint)
        canvas.drawCircle(outputLeft + circleP, outputBottom - circleP, circleSmR, paint)

        val circleR = 6 * cellMid
        canvas.drawCircle(outputLeft + circleP, outputTop + circleP, circleR, bigCirclePaint)
        canvas.drawCircle(outputRight - circleP, outputTop + circleP, circleR, bigCirclePaint)
        canvas.drawCircle(outputLeft + circleP, outputBottom - circleP, circleR, bigCirclePaint)

        ignoreMatrix.setRegion(0, 0, 7, 7)
        ignoreMatrix.setRegion(originalWidth - 7, 0, 7, 7)
        ignoreMatrix.setRegion(0, originalHeight - 7, 7, 7)
    }

    /**
     * 在二维码中间添加Logo图案
     */
    private fun addLogo(src: Bitmap, logo: Bitmap): Bitmap? {
        if (src == null) return null
        if (logo == null) return src

        val srcWidth = src.width
        val srcHeight = src.height
        val logoWidth = logo.width
        val logoHeight = logo.height

        if (srcWidth == 0 || srcHeight == 0) return null
        if (logoWidth == 0 || logoHeight == 0) return src

        // 计算logo缩放比例（二维码的1/6大小，让头像更小）
        val scaleFactor = srcWidth * 1.0f / 6 / logoWidth

        val bitmap = Bitmap.createBitmap(srcWidth, srcHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawBitmap(src, 0f, 0f, null)

            canvas.scale(scaleFactor, scaleFactor, srcWidth / 2f, srcHeight / 2f)

            // 将logo绘制在二维码中央
            canvas.drawBitmap(logo, (srcWidth - logoWidth) / 2f, (srcHeight - logoHeight) / 2f, null)

            canvas.save()
            canvas.restore()
        } catch (e: Exception) {
            android.util.Log.e("AddFriend", "addLogo failed", e)
            return src // 返回原二维码
        }

        return bitmap
    }

    /**
     * 将Bitmap处理成圆形
     */
    private fun getCircularBitmap(bitmap: Bitmap): Bitmap {
        val size = Math.min(bitmap.width, bitmap.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)

        val canvas = Canvas(output)
        val paint = Paint()
        paint.isAntiAlias = true

        val rect = Rect(0, 0, size, size)
        val rectF = RectF(rect)

        canvas.drawOval(rectF, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(bitmap, rect, rect, paint)

        return output
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        // 扫码页面现在自己处理验证和跳转，不再返回结果
    }

    // 点击空白区域取消搜索框选中状态
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // 如果搜索框有焦点
        if (etSearchField.hasFocus()) {
            // 检查点击位置是否在搜索框区域外
            val searchView = findViewById<LinearLayout>(R.id.searchInputWrapper)
            if (searchView != null) {
                val location = IntArray(2)
                searchView.getLocationOnScreen(location)
                val searchLeft = location[0]
                val searchTop = location[1]
                val searchRight = searchLeft + searchView.width
                val searchBottom = searchTop + searchView.height

                val x = ev.x
                val y = ev.y

                // 如果点击位置不在搜索框区域内，且输入框为空，则取消聚焦
                if (!(x >= searchLeft && x <= searchRight && y >= searchTop && y <= searchBottom)) {
                    if (etSearchField.text.isNullOrEmpty()) {
                        etSearchField.clearFocus()
                        immField?.hideSoftInputFromWindow(etSearchField.windowToken, 0)
                        belowContainerField.visibility = View.VISIBLE
                        searchWrapperField.setBackgroundResource(R.drawable.bg_search_input)
                        animateSearch(false)
                        // 隐藏搜索结果并清空
                        rvSearchField.visibility = View.GONE
                        adapterField.clearAndSet(emptyList())
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }


    /**
     * 从扫描文本中尝试解析出 userId（支持多种格式）
     * 支持示例：
     *  - app://user/12345
     *  - https://.../user/12345
     *  - 纯数字字符串 "12345"
     */
    private fun parseUserIdFromScan(text: String): Long? {
        try {
            // 直接纯数字
            val onlyDigits = text.trim().filter { it.isDigit() }
            if (onlyDigits.isNotEmpty() && onlyDigits.length <= 18) {
                return onlyDigits.toLongOrNull()
            }
            // 尝试按 '/' 分段，取最后一段数字
            val parts = text.trim().split("/", "?", "#")
            for (i in parts.size - 1 downTo 0) {
                val p = parts[i]
                val digits = p.filter { it.isDigit() }
                if (digits.isNotEmpty()) return digits.toLongOrNull()
            }
        } catch (_: Exception) {}
        return null
    }

    // 通讯录请求码
    private val REQUEST_READ_CONTACTS = 0x1002

    /**
     * 打开手机通讯录
     */
    private fun openContacts() {
        // 检查是否有通讯录权限
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            // 有权限，直接打开通讯录
            launchContactsApp()
        } else {
            // 没有权限，请求权限
            requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS), REQUEST_READ_CONTACTS)
        }
    }

    /**
     * 启动系统通讯录应用
     */
    private fun launchContactsApp() {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                type = "vnd.android.cursor.dir/contacts"
            }
            startActivity(intent)
        } catch (e: Exception) {
            // 如果上述方式失败，尝试使用通讯录 Intent
            try {
                val intent = Intent("android.intent.action.MAIN").apply {
                    addCategory("android.intent.category.LAUNCHER")
                    putExtra("initAction", "contact")
                }
                // 尝试找到通讯录应用
                val resolveInfo = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                if (resolveInfo != null) {
                    startActivity(intent)
                } else {
                    // 最后尝试使用常见的通讯录包名
                    val contactsIntent = Intent(Intent.ACTION_VIEW).apply {
                        data = android.provider.ContactsContract.Contacts.CONTENT_URI
                    }
                    startActivity(contactsIntent)
                }
            } catch (e2: Exception) {
                android.util.Log.e("AddFriend", "open contacts failed", e2)
                UnifiedToast.showCenter(this@AddFriendActivity, "无法打开通讯录", ColorTheme.DARK_TRANSPARENT)
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_READ_CONTACTS) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // 权限已授予，打开通讯录
                launchContactsApp()
            } else {
                // 权限被拒绝
                UnifiedToast.showCenter(this@AddFriendActivity, "需要通讯录权限才能查看", ColorTheme.DARK_TRANSPARENT)
            }
        }
    }

}


