package com.tiktok.android_app

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import androidx.appcompat.app.AppCompatActivity
import com.tiktok.android_app.utils.ImageLoader
import com.tiktok.android_app.utils.NumberFormatter
import com.tiktok.android_app.widget.CircleImageView
import android.widget.LinearLayout
import android.content.Intent
import android.view.Gravity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.ApiClient
import android.util.Log
import com.tiktok.android_app.network.ApiResponse
import com.tiktok.android_app.network.UserProfileResponse
import android.content.Context
import com.tiktok.android_app.utils.JwtUtils
import java.util.concurrent.CopyOnWriteArraySet
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.GridLayoutManager
import com.tiktok.android_app.adapter.VideoGridAdapter
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.VideoItem
import com.tiktok.android_app.VideoPlayActivity
import com.tiktok.android_app.ChatInfoActivity

/**
 * 用户个人主页（查看他人）
 * 点击搜索结果项进入此页面，展示顶部背景、头像、昵称、账号、粉丝/关注数，以及关注按钮
 */
class UserProfileActivity : AppCompatActivity() {
    // 防止重复点击的 pending 集合（用于当前正在发起关注请求的用户ID）
    private val pendingFollowRequests: MutableSet<Long> = CopyOnWriteArraySet()
    // 用户资料信息（从网络获取后存储）
    private var profile: com.tiktok.android_app.network.UserProfileResponse? = null

    // 视频列表相关变量
    private lateinit var rvUserVideos: RecyclerView
    private lateinit var videoGridAdapter: VideoGridAdapter
    private lateinit var emptyWorks: LinearLayout
    private var videoGridPage = 1
    private val videoGridPageSize = 9  // 每次加载9个视频（3列x3行）
    private var hasMoreVideos = true
    private var isVideoGridLoading = false
    private var currentUserId: Long = -1L  // 当前查看的用户ID
    private var statsUpdateHandler: android.os.Handler? = null
    private var statsUpdateRunnable: Runnable? = null
    private val STATS_UPDATE_INTERVAL = 10000L // 10秒

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_user_profile)

        // 从 Intent 中读取已传递的信息（搜索结果中有的字段）
        currentUserId = intent.getLongExtra("userId", -1L)
        val username = intent.getStringExtra("username") ?: ""
        val nickname = intent.getStringExtra("nickname") ?: ""
        val avatar = intent.getStringExtra("avatar") ?: ""
        val signature = intent.getStringExtra("signature") ?: ""
        val followerCount = intent.getLongExtra("followerCount", 0L)
        val followCount = intent.getLongExtra("followCount", 0L)
        val backgroundCover = intent.getStringExtra("backgroundCover") ?: ""

        // 绑定视图
        val ivCover = findViewById<ImageView>(R.id.ivProfileCover)
        val ivAvatar = findViewById<CircleImageView>(R.id.ivProfileAvatar)
        val tvName = findViewById<TextView>(R.id.tvProfileName)
        val tvDouyinId = findViewById<TextView>(R.id.tvProfileDouyinId)
        val tvFollowerCount = findViewById<TextView>(R.id.tvFollowerCount)
        val tvFollowingCount = findViewById<TextView>(R.id.tvFollowingCount)
        val tvSignature = findViewById<TextView>(R.id.tvProfileSignature)
        val btnBack = findViewById<View>(R.id.btnBackProfile)
        val btnMenu = findViewById<View>(R.id.btnMenuProfile)
        val tvLikeCount = findViewById<TextView>(R.id.tvLikeCount)
        val btnFollowText = findViewById<TextView>(R.id.btnFollow)
        val btnMessage = findViewById<ImageView>(R.id.btnMessage)
        val locationTag = findViewById<TextView>(R.id.tvLocationTag)
        val genderTag = findViewById<TextView>(R.id.tvGenderTag)
        emptyWorks = findViewById(R.id.emptyWorks)

        // 点击返回
        btnBack.setOnClickListener { finish() }
        btnMenu.setOnClickListener {
            // 跳转到好友设置页面
            val intent = Intent(this, ChatInfoActivity::class.java).apply {
                putExtra(ChatInfoActivity.EXTRA_OTHER_USER_ID, currentUserId)
                putExtra(ChatInfoActivity.EXTRA_OTHER_USER_NAME, nickname.ifBlank { username })
                putExtra(ChatInfoActivity.EXTRA_OTHER_USER_AVATAR, avatar)
            }
            startActivity(intent)
        }

        // 填充文本
        // 填充基本信息
        tvName.text = nickname
        tvDouyinId.text = "抖音号: $username"
        tvSignature.text = if (signature.isNullOrBlank()) "这个人很懒，什么都没写" else signature
        tvFollowerCount.text = NumberFormatter.formatCount(followerCount)
        tvFollowingCount.text = NumberFormatter.formatCount(followCount)
        tvLikeCount.text = NumberFormatter.formatCount(intent.getLongExtra("likeCount", 0L))

        // 初始基于 intent 的标签显示（可能为空），后续会尝试从服务端拉取完整资料并更新
        val intentLocation = intent.getStringExtra("location") ?: ""
        if (intentLocation.isNullOrBlank()) {
            locationTag.visibility = View.GONE
        } else {
            locationTag.visibility = View.VISIBLE
            locationTag.text = intentLocation
        }
        val intentGender = intent.getStringExtra("gender") ?: ""
        if (intentGender.isNullOrBlank()) {
            genderTag.visibility = View.GONE
        } else {
            genderTag.visibility = View.VISIBLE
            genderTag.text = intentGender
        }

        // 加载头像与封面，若为空则显示默认图
        // 加载图片（头像带白色外圈由布局容器实现）
        ImageLoader.loadCircleImageOptimized(this, avatar ?: "", ivAvatar)
        if (backgroundCover.isNullOrBlank()) {
            // 尝试从后端拉取该用户的完整资料以获取封面（如果服务端支持）
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val userApi = ApiClient.createService(UserApiService::class.java)
                    val resp = userApi.getUserById(currentUserId)
                    withContext(Dispatchers.Main) {
                        if (resp.isSuccessful) {
                            val body = resp.body()
                            val profile = body?.data
                            val remoteCover = profile?.backgroundCover ?: ""
                            if (!remoteCover.isNullOrBlank()) {
                                ImageLoader.loadImageFromCacheFirst(this@UserProfileActivity, remoteCover, ivCover)
                            } else {
                                ivCover.setImageResource(R.drawable.background)
                            }
                            // 更新昵称和抖音号（用于常访的人入口等未传递用户信息的情况）
                            if (profile != null) {
                                if (!profile.nickname.isNullOrBlank() && tvName.text.isBlank()) {
                                    tvName.text = profile.nickname
                                }
                                if (!profile.username.isNullOrBlank() && tvDouyinId.text.isBlank()) {
                                    tvDouyinId.text = "抖音号: ${profile.username}"
                                }
                            }
                        } else {
                            ivCover.setImageResource(R.drawable.background)
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        ivCover.setImageResource(R.drawable.background)
                    }
                }
            }
        } else {
            ImageLoader.loadImageFromCacheFirst(this, backgroundCover, ivCover)
        }

        // 无论 intent 是否包含完整字段，异步请求后端最新用户资料以更新标签/签名等
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val userApi = ApiClient.createService(UserApiService::class.java)
                val resp = userApi.getUserById(currentUserId)
                withContext(Dispatchers.Main) {
                    if (resp.isSuccessful) {
                        val body = resp.body()
                        this@UserProfileActivity.profile = body?.data
                        val profile: UserProfileResponse? = body?.data
                        if (profile != null) {
                            // 更新签名（若服务端有更完整数据）
                            if (!profile.signature.isNullOrBlank()) {
                                tvSignature.text = profile.signature
                            }
                            // 更新统计数字显示
                            tvLikeCount.text = NumberFormatter.formatCount(profile.likeCount)
                            tvFollowerCount.text = NumberFormatter.formatCount(profile.followerCount)
                            tvFollowingCount.text = NumberFormatter.formatCount(profile.followCount)

                            // 更新头像（如果 server 返回非空）
                            if (!profile.avatar.isNullOrBlank()) {
                                ImageLoader.loadCircleImageOptimized(this@UserProfileActivity, profile.avatar, ivAvatar)
                            }

                            // 更新昵称和抖音号（如果服务端返回非空）
                            if (!profile.nickname.isNullOrBlank()) {
                                tvName.text = profile.nickname
                            }
                            if (!profile.username.isNullOrBlank()) {
                                tvDouyinId.text = "抖音号: ${profile.username}"
                            }

                            // 更新封面（如果 server 返回非空）
                            if (!profile.backgroundCover.isNullOrBlank()) {
                                ImageLoader.loadImageFromCacheFirst(this@UserProfileActivity, profile.backgroundCover, ivCover)
                            }

                            // 地点与性别：若为空则隐藏，否则显示
                            if (profile.location.isNullOrBlank()) {
                                locationTag.visibility = View.GONE
                            } else {
                                locationTag.visibility = View.VISIBLE
                                locationTag.text = profile.location
                            }
                            // gender 字段为 Int（0/1/2）或字符串，适配常见情况
                            val genderText = when {
                                profile.gender == 1 -> "男"
                                profile.gender == 2 -> "女"
                                profile.gender == 0 -> "" // 不显示
                                else -> "" // fallback
                            }
                            if (genderText.isBlank()) {
                                genderTag.visibility = View.GONE
                            } else {
                                genderTag.visibility = View.VISIBLE
                                genderTag.text = genderText
                            }
                            // 更新关注按钮样式与点击逻辑（使用服务端返回的 profile 信息）
                            updateProfileFollowButton(profile, btnFollowText, userApi, currentUserId)
                        }
                    }
                }
            } catch (e: Exception) {
                // 忽略网络错误，保持已有 UI
            }
        }
        // 关注与私信按钮逻辑（默认先不绑定，实际绑定在 updateProfileFollowButton 中）
        // btnFollowText 的点击由 updateProfileFollowButton 在拉取到 profile 后设置
        btnMessage.setOnClickListener {
            // 打开私信聊天页面
            try {
                val displayName = profile?.nickname ?: profile?.username ?: nickname ?: username ?: "用户"
                val intent = Intent(this, ChatActivity::class.java).apply {
                    putExtra("otherUserId", currentUserId)
                    putExtra("otherUserName", displayName)
                }
                startActivity(intent)
            } catch (e: Exception) {
                android.util.Log.e("UserProfileActivity", "Failed to open chat: ${e.message}")
                UnifiedToast.showCenter(this, "打开聊天失败", ColorTheme.DARK_TRANSPARENT)
            }
        }

        // 作品为空时显示占位，后续如有作品列表则替换该区域
        emptyWorks.visibility = View.VISIBLE

        // 初始化视频列表RecyclerView
        initVideoGrid()

        // 加载用户视频列表
        loadUserVideos()

        // 初始化定时更新Handler
        statsUpdateHandler = android.os.Handler(android.os.Looper.getMainLooper())
    }

    /**
     * 初始化视频网格RecyclerView
     */
    private fun initVideoGrid() {
        rvUserVideos = findViewById(R.id.rvUserVideos)
        
        // 设置GridLayoutManager，3列
        val layoutManager = GridLayoutManager(this, 3)
        rvUserVideos.layoutManager = layoutManager
        
        // 创建Adapter（点击封面只跳转播放页，不自动播放）
        videoGridAdapter = VideoGridAdapter(mutableListOf()) { videoItem ->
            // 点击视频封面，跳转到视频播放页面
            // 传递视频ID数组和当前点击位置
            // 他人主页：传递 isOwnProfile=false，隐藏更多按钮但启用点赞评论收藏功能
            val videoIds = videoGridAdapter.getVideos().map { it.videoId }.toLongArray()
            val currentPosition = videoGridAdapter.getVideos().indexOfFirst { it.videoId == videoItem.videoId }
            val intent = VideoPlayActivity.newIntent(this, videoIds, currentPosition.coerceAtLeast(0), false)
            startActivity(intent)
        }
        rvUserVideos.adapter = videoGridAdapter

        // 设置滚动监听，实现分页加载
        rvUserVideos.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                // 向下滚动时加载更多
                if (dy > 0) {
                    val lastVisibleItemPosition = layoutManager.findLastVisibleItemPosition()
                    val totalItemCount = layoutManager.itemCount
                    // 当滚动到倒数第3个位置时加载更多
                    if (lastVisibleItemPosition >= totalItemCount - 3 && !isVideoGridLoading && hasMoreVideos) {
                        loadUserVideos(refresh = false)
                    }
                }
            }
        })
    }

    /**
     * 加载用户视频列表
     */
    private fun loadUserVideos(refresh: Boolean = true) {
        if (isVideoGridLoading) return

        if (refresh) {
            videoGridPage = 1
            hasMoreVideos = true
        }

        isVideoGridLoading = true

        // 隐藏空状态，显示视频列表
        if (refresh) {
            emptyWorks.visibility = View.GONE
            rvUserVideos.visibility = View.VISIBLE
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val videoApi = ApiClient.createService(VideoApiService::class.java)
                val response = videoApi.getUserVideos(currentUserId, videoGridPage, videoGridPageSize)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val apiResponse = response.body()
                        if (apiResponse?.code == 200 && apiResponse.data != null) {
                            val videoListResponse = apiResponse.data

                            if (refresh) {
                                videoGridAdapter.setVideos(videoListResponse.videos)
                            } else {
                                videoGridAdapter.addVideos(videoListResponse.videos)
                            }
                            hasMoreVideos = videoListResponse.hasMore

                            // 更新页码
                            if (hasMoreVideos) {
                                videoGridPage++
                            }

                            // 更新空状态显示
                            if (videoGridAdapter.itemCount == 0) {
                                emptyWorks.visibility = View.VISIBLE
                                rvUserVideos.visibility = View.GONE
                            } else {
                                emptyWorks.visibility = View.GONE
                                rvUserVideos.visibility = View.VISIBLE
                            }

                            Log.d("UserProfileActivity", "Loaded ${videoListResponse.videos.size} videos, hasMore: $hasMoreVideos")
                        } else {
                            Log.e("UserProfileActivity", "API error: ${apiResponse?.message}")
                        }
                    } else {
                        Log.e("UserProfileActivity", "API request failed: ${response.code()}")
                    }
                    isVideoGridLoading = false
                }
            } catch (e: Exception) {
                Log.e("UserProfileActivity", "Failed to load user videos", e)
                withContext(Dispatchers.Main) {
                    isVideoGridLoading = false
                    // 如果加载失败且没有数据，显示空状态
                    if (videoGridAdapter.itemCount == 0) {
                        emptyWorks.visibility = View.VISIBLE
                        rvUserVideos.visibility = View.GONE
                    }
                }
            }
        }
    }

    // 使用 NumberFormatter 统一数字格式
    private fun dpToPx(dp: Int): Int {
        val density = resources.displayMetrics.density
        return (dp * density + 0.5f).toInt()
    }

    /**
     * 启动定时更新视频数据
     */
    private fun startVideoStatsUpdate() {
        if (statsUpdateRunnable != null) return

        statsUpdateRunnable = object : Runnable {
            override fun run() {
                refreshVideoLikes()
                statsUpdateHandler?.postDelayed(this, STATS_UPDATE_INTERVAL)
            }
        }
        statsUpdateHandler?.post(statsUpdateRunnable!!)
    }

    /**
     * 停止定时更新视频数据
     */
    private fun stopVideoStatsUpdate() {
        statsUpdateRunnable?.let {
            statsUpdateHandler?.removeCallbacks(it)
        }
        statsUpdateRunnable = null
    }

    /**
     * 刷新视频点赞数
     */
    private fun refreshVideoLikes() {
        val videos = videoGridAdapter.getVideos()
        if (videos.isEmpty()) return

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val videoApi = ApiClient.createService(VideoApiService::class.java)
                // 获取用户视频列表以更新点赞数
                val response = videoApi.getUserVideos(currentUserId, 1, videoGridAdapter.itemCount)

                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val apiResponse = response.body()
                        if (apiResponse?.code == 200 && apiResponse.data != null) {
                            val updatedVideos = apiResponse.data.videos

                            // 遍历当前视频列表，更新点赞数
                            val currentVideos = videoGridAdapter.getVideos().toMutableList()
                            var hasChanges = false

                            for (i in currentVideos.indices) {
                                val currentVideo = currentVideos[i]
                                val updatedVideo = updatedVideos.find { it.videoId == currentVideo.videoId }
                                if (updatedVideo != null && updatedVideo.likeCount != currentVideo.likeCount) {
                                    currentVideos[i] = currentVideo.copy(likeCount = updatedVideo.likeCount)
                                    hasChanges = true
                                }
                            }

                            if (hasChanges) {
                                videoGridAdapter.setVideos(currentVideos)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("UserProfileActivity", "Failed to refresh video likes", e)
            }
        }
    }

    /**
     * 获取当前用户ID（从 token 中解析）
     */
    private fun getCurrentUserId(): Long? {
        return try {
            val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", "") ?: ""
            if (token.isNotEmpty()) JwtUtils.getUserIdFromToken(token) else null
        } catch (e: Exception) {
            android.util.Log.e("UserProfileActivity", "获取当前用户ID失败", e)
            null
        }
    }

    /**
     * 更新用户主页关注按钮样式并绑定乐观更新点击逻辑
     */
    private fun updateProfileFollowButton(
        profile: UserProfileResponse,
        btn: TextView,
        userApi: UserApiService,
        userId: Long
    ) {
        // currentFollowState: 当前用户是否已关注此用户（me -> other）
        var currentFollowState = profile.isFollowed
        // otherFollowsMe: 对方是否关注当前用户（other -> me），需要通过关系接口查询以确保准确性
        var otherFollowsMe = false

        // 样式应用函数
        fun applyMutualStyle() {
            btn.text = "互相关注 ▾"
            btn.setBackgroundResource(R.drawable.bg_follow_gray)
            btn.setTextColor(resources.getColor(android.R.color.white))
            btn.setPadding(dpToPx(12), btn.paddingTop, dpToPx(12), btn.paddingBottom)
        }
        fun applyReciprocateStyle() {
            btn.text = "+ 回关"
            btn.setBackgroundResource(R.drawable.bg_follow_pink)
            btn.setTextColor(resources.getColor(android.R.color.white))
            btn.setPadding(dpToPx(16), btn.paddingTop, dpToPx(16), btn.paddingBottom)
        }
        fun applyFollowedStyle() {
            btn.text = "已关注 ▾"
            btn.setBackgroundResource(R.drawable.bg_follow_gray)
            btn.setTextColor(resources.getColor(android.R.color.white))
            btn.setPadding(dpToPx(12), btn.paddingTop, dpToPx(12), btn.paddingBottom)
        }
        fun applyDefaultFollowStyle() {
            btn.text = "+ 关注"
            btn.setBackgroundResource(R.drawable.bg_follow_pink)
            btn.setTextColor(resources.getColor(android.R.color.white))
            btn.setPadding(dpToPx(16), btn.paddingTop, dpToPx(16), btn.paddingBottom)
        }

        // Helper: 根据当前两边的关注关系更新按钮样式（主线程调用）
        fun refreshButtonStyle() {
            when {
                currentFollowState && otherFollowsMe -> applyMutualStyle()           // 互关
                !currentFollowState && otherFollowsMe -> applyReciprocateStyle()    // 对方关注我，我未关注 -> 回关
                currentFollowState && !otherFollowsMe -> applyFollowedStyle()       // 我已关注，对方未关注 -> 已关注
                else -> applyDefaultFollowStyle()                                   // 陌生人 -> +关注
            }
        }

        // 首次先使用 profile 提供的 isFollowed，再异步查询对方是否关注我以得出最终展示
        refreshButtonStyle()

        // 异步查询：请求对方的 following 列表，判断是否包含当前用户
        val currentUserId = getCurrentUserId()
        android.util.Log.d("UserProfileActivity", "检查关系：profile.userId=$userId, currentUserId=$currentUserId, profile.isFollowed=${profile.isFollowed}, profile.mutualFollowCount=${profile.mutualFollowCount}")
        if (currentUserId != null) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val msgApi = ApiClient.createService(com.tiktok.android_app.network.MessagePageApiService::class.java)
                    // 请求对方关注列表，尝试拉取较多项以覆盖常见情况
                    val resp = msgApi.getFollowingUsers(userId, page = 0, pageSize = 100)
                    if (resp.isSuccessful && resp.body()?.data != null) {
                        val raw = resp.body()!!.data!!
                        // 后端可能返回两种形式：直接 List<Long> 或者 Map 包含 "users" 列表。兼容两种情况。
                        val followingIds: List<Long> = when (raw) {
                            is List<*> -> {
                                raw.mapNotNull { it?.toString()?.toLongOrNull() }
                            }
                            is Map<*, *> -> {
                                val usersObj = raw["users"]
                                if (usersObj is List<*>) {
                                    usersObj.mapNotNull { it?.toString()?.toLongOrNull() }
                                } else {
                                    emptyList()
                                }
                            }
                            else -> emptyList()
                        }

                        // 打印返回的列表和 contains 检查，便于定位问题
                        android.util.Log.d("UserProfileActivity", "followingList.size=${followingIds.size}, followingList=${followingIds.take(20)}")
                        otherFollowsMe = followingIds.contains(currentUserId)
                        android.util.Log.d("UserProfileActivity", "otherFollowsMe after check: $otherFollowsMe (contains=${followingIds.contains(currentUserId)})")
                    } else {
                        // 失败时记录原因并保守处理：使用 profile.mutualFollowCount 作为兜底判断（兼容老后端）
                        android.util.Log.w("UserProfileActivity", "getFollowingUsers returned empty or null data, code=${resp.code()}, body=${resp.body()}")
                        otherFollowsMe = profile.mutualFollowCount > 0 && profile.isFollowed
                    }
                } catch (e: Exception) {
                    // 网络错误时记录并兜底判断
                    android.util.Log.e("UserProfileActivity", "Failed to fetch following list for $userId", e)
                    otherFollowsMe = profile.mutualFollowCount > 0 && profile.isFollowed
                } finally {
                    // 切回主线程更新 UI
                    withContext(Dispatchers.Main) {
                        refreshButtonStyle()
                    }
                }
            }
        } else {
            // 未登录用户，始终显示默认关注样式
            applyDefaultFollowStyle()
        }

        // click listener: optimistic update，点击根据当前状态发起 follow/unfollow 请求
        btn.setOnClickListener {
            val loggedInUserId = getCurrentUserId()
            if (loggedInUserId == null) {
                UnifiedToast.showCenter(this@UserProfileActivity, "请先登录", ColorTheme.DARK_TRANSPARENT)
                return@setOnClickListener
            }

            // 防止重复点击
            if (pendingFollowRequests.contains(userId)) return@setOnClickListener
            pendingFollowRequests.add(userId)

            val previouslyFollowed = currentFollowState
            val oldOtherFollowsMe = otherFollowsMe

            // Optimistic UI update: 如果当前未关注且对方关注我（回关场景），点击后应变为互相关注；
            // 否则按普通切换处理
            if (!previouslyFollowed) {
                // optimistic set to followed (或互相关注)
                currentFollowState = true
                if (otherFollowsMe) {
                    // 变为互相关注
                    applyMutualStyle()
                } else {
                    applyFollowedStyle()
                }
            } else {
                // 取消关注（optimistic）
                currentFollowState = false
                // 取消后若对方仍关注我，应显示回关；否则显示默认关注
                if (otherFollowsMe) {
                    applyReciprocateStyle()
                } else {
                    applyDefaultFollowStyle()
                }
            }

            // 执行网络请求
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val action = if (currentFollowState) "follow" else "unfollow"
                    val resp = userApi.followUser(userId, com.tiktok.android_app.network.FollowRequest(action))
                    withContext(Dispatchers.Main) {
                        if (!resp.isSuccessful) {
                            // revert to previous state on failure
                            currentFollowState = previouslyFollowed
                            otherFollowsMe = oldOtherFollowsMe
                            refreshButtonStyle()
                            UnifiedToast.showCenter(this@UserProfileActivity, "操作失败: ${resp.code()}", ColorTheme.DARK_TRANSPARENT)
                        } else {
                            // 成功后保持 currentFollowState，若当前为 follow 且 otherFollowsMe 为 true，则最终为互关
                            // 对 follower/following 计数的更新可以在后续从服务端拉取时刷新
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        // revert UI
                        currentFollowState = previouslyFollowed
                        otherFollowsMe = oldOtherFollowsMe
                        refreshButtonStyle()
                        UnifiedToast.showCenter(this@UserProfileActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                    }
                } finally {
                    pendingFollowRequests.remove(userId)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 页面可见时启动定时更新
        startVideoStatsUpdate()
    }

    override fun onPause() {
        super.onPause()
        // 页面不可见时停止定时更新
        stopVideoStatsUpdate()
    }

    override fun onDestroy() {
        super.onDestroy()
        // 确保Handler被清理
        stopVideoStatsUpdate()
        statsUpdateHandler = null
    }
}


