package com.tiktok.android_app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.Animation
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.RotateAnimation
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.tiktok.android_app.model.Video
import com.tiktok.android_app.manager.VideoCacheManager
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.UserApiService
import com.tiktok.android_app.network.UserProfileResponse
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.VideoItem
import com.tiktok.android_app.network.RecommendApiService
import com.tiktok.android_app.UserProfileActivity
import com.tiktok.android_app.player.TikTokVideoPlayer
import com.tiktok.android_app.ui.BottomSheetCommentFragment
import com.tiktok.android_app.ui.ShareBottomSheetFragment
import com.tiktok.android_app.ui.ShareFriendsBottomSheetFragment
import com.tiktok.android_app.ChatActivity
import com.tiktok.android_app.utils.NumberFormatter
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.BehaviorReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Response
import org.json.JSONArray
import com.google.gson.Gson
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 视频播放页面
 * 用于"我"页面点击视频后的全屏播放
 * 支持在当前Tab内的多条视频之间滑动
 */
class VideoPlayActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "VideoPlayActivity"
        const val EXTRA_VIDEO_LIST = "extra_video_list"
        const val EXTRA_CURRENT_POSITION = "extra_current_position"
        const val EXTRA_VIDEO_IDS = "extra_video_ids"
        const val EXTRA_IS_OWN_PROFILE = "extra_is_own_profile"
        
        // 结果码
        const val RESULT_VIDEO_DELETED = 1001
        const val RESULT_VIDEO_UPDATED = 1002
        const val EXTRA_DELETED_VIDEO_ID = "extra_deleted_video_id"

        fun newIntent(context: Context, videos: List<VideoItem>, currentPosition: Int, isOwnProfile: Boolean = false): Intent {
            val intent = Intent(context, VideoPlayActivity::class.java)
            // 传递视频ID列表用于后续API调用
            val videoIds = videos.map { it.videoId }.toLongArray()
            intent.putExtra(EXTRA_VIDEO_IDS, videoIds)
            intent.putExtra(EXTRA_CURRENT_POSITION, currentPosition)
            intent.putExtra(EXTRA_IS_OWN_PROFILE, isOwnProfile)
            return intent
        }

        // 使用简化方式传递视频列表 - 只传递必要信息
        fun newIntent(context: Context, videoIds: LongArray, currentPosition: Int, isOwnProfile: Boolean = false): Intent {
            val intent = Intent(context, VideoPlayActivity::class.java)
            intent.putExtra(EXTRA_VIDEO_IDS, videoIds)
            intent.putExtra(EXTRA_CURRENT_POSITION, currentPosition)
            intent.putExtra(EXTRA_IS_OWN_PROFILE, isOwnProfile)
            return intent
        }
    }

    // UI组件
    private lateinit var videoViewPager: ViewPager2
    private lateinit var btnBack: ImageView
    private lateinit var loadingProgressBar: ProgressBar

    // 数据
    private var videoIds: LongArray = longArrayOf()
    private var currentPosition: Int = 0
    private var isOwnProfile: Boolean = false  // 是否为自己的主页
    private var videoAdapter: VideoPagerAdapter? = null
    private var currentVideo: VideoItem? = null
    private var currentUserProfile: UserProfileResponse? = null

    // API
    private val api by lazy { ApiClient.createService(VideoApiService::class.java) }
    private val userApi by lazy { ApiClient.createService(UserApiService::class.java) }
    // 使用推荐API服务（行为上报接口）
    private val recommendApi by lazy { ApiClient.createRecommendService(RecommendApiService::class.java) }
    
    // 视频缓存管理器
    private val videoCacheManager by lazy { VideoCacheManager.getInstance(this) }

    // 线程池用于预加载视频
    private val executorService: ExecutorService = Executors.newFixedThreadPool(3)

    // 定时更新视频数据
    private val handler = Handler(Looper.getMainLooper())
    private var updateStatsRunnable: Runnable? = null
    private val UPDATE_INTERVAL = 5000L // 5秒

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_play)

        // 获取传递的数据
        videoIds = intent.getLongArrayExtra(EXTRA_VIDEO_IDS) ?: longArrayOf()
        currentPosition = intent.getIntExtra(EXTRA_CURRENT_POSITION, 0)
        isOwnProfile = intent.getBooleanExtra(EXTRA_IS_OWN_PROFILE, false)

        if (videoIds.isEmpty()) {
            UnifiedToast.showCenter(this@VideoPlayActivity, "没有视频数据", ColorTheme.DARK_TRANSPARENT)
            finish()
            return
        }

        initViews()
        setupViewPager()
        setupClickListeners()
        loadCurrentUserInfo()
        loadVideoData()
    }

    private fun initViews() {
        videoViewPager = findViewById(R.id.videoViewPager)
        btnBack = findViewById(R.id.btnBack)
        loadingProgressBar = findViewById(R.id.loadingProgressBar)
        
        // 视频交互组件现在由Adapter中的ViewHolder管理
    }

    private fun setupViewPager() {
        // 只加载当前视频，不预加载前后视频
        val currentVideoId = videoIds.getOrNull(currentPosition) ?: 0L
        videoAdapter = VideoPagerAdapter(listOf(currentVideoId), isOwnProfile) { video ->
            currentVideo = video
        }
        videoViewPager.adapter = videoAdapter
        videoViewPager.orientation = ViewPager2.ORIENTATION_VERTICAL

        // 禁用用户滑动 - 用户只能查看当前视频
        videoViewPager.isUserInputEnabled = false

        // 禁用过度滚动
        videoViewPager.overScrollMode = View.OVER_SCROLL_NEVER

        // 设置初始位置
        videoViewPager.setCurrentItem(0, false)
    }

    /**
     * 页面滚动停止后的处理
     */
    private fun handlePageSettled(position: Int) {
        // 先暂停之前的视频（如果存在）
        if (position > 0) {
            videoAdapter?.pause(position - 1)
        }

        // 更新当前位置
        currentPosition = position

        // 获取当前页面的视频并播放
        val cachedVideo = videoAdapter?.getVideoAtPosition(position)
        if (cachedVideo != null) {
            // 缓存中有视频，直接绑定并播放
            videoAdapter?.bindAndPlayVideo(position, cachedVideo)
            currentVideo = cachedVideo
        } else {
            // 缓存中没有视频，触发加载
            videoAdapter?.notifyItemChanged(position)
        }

        // 加载新位置的视频数据（用于更新详细信息）
        loadVideoData()
    }

    private fun setupClickListeners() {
        // 返回按钮
        btnBack.setOnClickListener {
            finish()
        }
        
        // 其他点击事件现在由Adapter中的ViewHolder处理
    }

    /**
     * 启动定时更新视频数据
     */
    private fun startVideoStatsUpdate() {
        updateStatsRunnable = object : Runnable {
            override fun run() {
                updateCurrentVideoStats()
                handler.postDelayed(this, UPDATE_INTERVAL)
            }
        }
        handler.post(updateStatsRunnable!!)
    }

    /**
     * 停止定时更新视频数据
     */
    private fun stopVideoStatsUpdate() {
        updateStatsRunnable?.let {
            handler.removeCallbacks(it)
        }
        updateStatsRunnable = null
    }

    /**
     * 更新当前视频的统计数据（点赞、评论、收藏、分享数）
     */
    private fun updateCurrentVideoStats() {
        val videoId = videoIds.getOrNull(currentPosition) ?: return
        Log.d(TAG, "updateCurrentVideoStats: checking videoId=$videoId")

        // 获取当前用户ID
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = if (token != null) {
            try {
                com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token)
            } catch (e: Exception) {
                0L
            }
        } else {
            0L
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 使用 RecommendApiService 获取视频详情（与首页一致）
                val response = recommendApi.getVideoDetail(videoId, userId)
                if (response.isSuccessful) {
                    val video = response.body()?.data
                    if (video != null) {
                        withContext(Dispatchers.Main) {
                            // 将 Video 转换为 VideoItem
                            val videoItem = convertVideoToVideoItem(video)
                            // 检查视频是否已下架 (status = 5)
                            if (videoItem.status == 5) {
                                handleRemovedVideo()
                                return@withContext
                            }
                            // 更新 currentVideo 以保持数据一致性
                            currentVideo = videoItem
                            // 更新缓存中的视频数据
                            videoAdapter?.updateVideoStats(currentPosition, videoItem)
                        }
                    }
                } else {
                    // 处理视频已下架的情况（后端返回404错误）
                    if (response.code() == 404) {
                        Log.d(TAG, "Video removed detected in updateCurrentVideoStats (404)")
                        withContext(Dispatchers.Main) {
                            handleRemovedVideo()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update video stats", e)
            }
        }
    }

    /**
     * 加载当前用户信息
     */
    private fun loadCurrentUserInfo() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = userApi.getUserProfile()
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful && response.body()?.data != null) {
                        currentUserProfile = response.body()!!.data!!
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load user info", e)
            }
        }
    }

    private fun loadVideoData() {
        val videoId = videoIds.getOrNull(currentPosition) ?: return

        // 显示加载中
        loadingProgressBar.visibility = View.VISIBLE

        // 获取当前用户ID
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = if (token != null) {
            try {
                com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token)
            } catch (e: Exception) {
                0L
            }
        } else {
            0L
        }

        CoroutineScope(Dispatchers.IO).launch {
            Log.d(TAG, "loadVideoData: fetching video details for videoId=$videoId")
            try {
                // 使用 RecommendApiService 获取视频详情（与首页一致，能正确返回点赞状态）
                val response = recommendApi.getVideoDetail(videoId, userId)
                Log.d(TAG, "loadVideoData: response received, code=${response.code()}")
                withContext(Dispatchers.Main) {
                    loadingProgressBar.visibility = View.GONE
                    if (response.isSuccessful) {
                        response.body()?.data?.let { videoDetail ->
                            // 将 Video 转换为 VideoItem
                            val videoItem = convertVideoToVideoItem(videoDetail)

                            // 检查视频是否已下架 (status = 5)
                            if (videoItem.status == 5) {
                                handleRemovedVideo()
                                return@withContext
                            }

                            currentVideo = videoItem
                            // 使用 updateVideoStats 只更新统计数据，避免完全重新绑定导致点赞状态被重置
                            videoAdapter?.updateVideoStats(currentPosition, videoItem)
                        }
                    } else {
                        // 处理视频已下架的情况（后端返回404错误）
                        if (response.code() == 404) {
                            Log.d(TAG, "Video removed detected (404), calling handleRemovedVideo")
                            handleRemovedVideo()
                            return@withContext
                        }
                        Log.e(TAG, "Failed to load video: ${response.code()}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading video: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    loadingProgressBar.visibility = View.GONE
                }
            }
        }
    }

    /**
     * 处理已下架的视频
     * 显示提示，从列表中移除，延迟1秒后切换到下一个视频
     */
    private fun handleRemovedVideo() {
        Log.d(TAG, "handleRemovedVideo called, currentPosition=$currentPosition, videoIds=${videoIds.contentToString()}")
        
        // 显示提示，留在当前页（不切换、不退出）
        UnifiedToast.showCenter(this, "该视频已下架", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT)
    }

    /**
     * 将 Video 模型转换为 VideoItem 模型
     */
    private fun convertVideoToVideoItem(video: Video): VideoItem {
        return VideoItem(
            videoId = video.videoId,
            title = video.title,
            description = video.description,
            cover = video.cover,
            videoUrl = video.videoUrl,
            duration = video.duration,
            viewCount = video.viewCount,
            likeCount = video.likeCount,
            commentCount = video.commentCount,
            shareCount = video.shareCount,
            favoriteCount = video.favoriteCount,
            createdAt = video.createdAt ?: "",
            tags = video.tags,
            privacy = video.privacy,
            isLiked = video.isLiked,
            isCollected = video.isFavorited,
            userId = video.userId,
            username = video.author?.username,
            nickname = video.author?.nickname,
            avatar = video.author?.avatar,
            signature = video.author?.signature,
            gender = video.author?.gender,
            followCount = video.author?.followCount,
            followerCount = video.author?.followerCount,
            videoCount = video.author?.videoCount,
            isFollowed = video.author?.isFollowed
        )
    }

    override fun onResume() {
        super.onResume()
        // 恢复播放
        videoAdapter?.resume(currentPosition)
        // 启动定时更新视频数据（点赞、评论、收藏数量）
        startVideoStatsUpdate()
    }

    override fun onPause() {
        super.onPause()
        // 暂停播放
        videoAdapter?.pause(currentPosition)
        // 暂停定时更新视频数据
        stopVideoStatsUpdate()
    }

    override fun onDestroy() {
        super.onDestroy()
        // 停止定时更新
        stopVideoStatsUpdate()
        executorService.shutdown()
    }

    /**
     * VideoPagerAdapter - ViewPager2的适配器
     */
    inner class VideoPagerAdapter(
        private val videoIds: List<Long>,
        private val isOwnProfile: Boolean = false,
        private val onVideoLoaded: (VideoItem) -> Unit
    ) : RecyclerView.Adapter<VideoPagerAdapter.VideoViewHolder>() {

        private val videoCache = mutableMapOf<Int, VideoItem?>()
        private val playingPlayers = mutableMapOf<Int, TikTokVideoPlayer>()

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_video_play_page, parent, false)
            return VideoViewHolder(view)
        }

        override fun onViewRecycled(holder: VideoViewHolder) {
            super.onViewRecycled(holder)
            // 视图回收时暂停播放器，但不释放
            // 这样 RecyclerView 复用时可以继续使用这个播放器
            val position = holder.bindingAdapterPosition
            if (position != RecyclerView.NO_POSITION) {
                // 从播放器引用中移除
                playingPlayers.remove(position)
                // 只暂停，不释放播放器（这样复用时可以继续使用）
                holder.videoPlayer.pause()
            }
        }

        override fun onBindViewHolder(holder: VideoViewHolder, position: Int) {
            val videoId = videoIds[position]
            val cachedVideo = videoCache[position]

            // 记录当前应该播放的位置
            val currentPage = videoViewPager.currentItem

            // 设置自动播放状态：只有当前页面才启用
            // 注意：这里不直接使用 position == currentPage 判断，因为快速滑动时可能不准确
            // 自动播放状态由外部 onPageSelected 控制，这里只负责加载数据
            holder.videoPlayer.autoPlayEnabled = (position == currentPage)

            if (cachedVideo != null) {
                // 有缓存，检查是否需要绑定
                // 只有当位置匹配且是当前可见页面时才绑定并播放
                if (position == currentPage) {
                    // 当前页面：绑定视频并播放
                    holder.bind(cachedVideo, position)
                    onVideoLoaded(cachedVideo)
                }
                // 注意：非当前页面的视频不需要预加载到播放器，只需要确保缓存存在
            } else {
                // 没有缓存，加载视频数据
                // 无论是否当前页面，都需要加载数据
                loadVideo(holder, videoId, position)
            }
        }

        /**
         * 预下载视频到本地缓存（不初始化播放器）
         */
        private fun preloadVideoToCache(video: VideoItem) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val videoId = video.videoId.toString()
                    val cachedPath = videoCacheManager.getVerifiedLocalCachePath(videoId)
                    if (cachedPath == null) {
                        // 开始预下载
                        val videoModel = Video(
                            videoId = video.videoId,
                            userId = 0L,
                            title = video.title ?: "",
                            description = video.description ?: "",
                            cover = video.cover ?: "",
                            videoUrl = video.videoUrl ?: "",
                            duration = video.duration,
                            size = 0L,
                            width = 0,
                            height = 0,
                            fps = 0,
                            bitrate = 0L,
                            format = "",
                            tags = emptyList(),
                            privacy = video.privacy ?: 0,
                            status = 2,
                            viewCount = 0,
                            likeCount = 0,
                            commentCount = 0,
                            shareCount = 0L,
                            favoriteCount = 0L,
                            isLiked = false,
                            isFavorited = false,
                            createdAt = video.createdAt,
                            author = com.tiktok.android_app.model.User(
                                userId = 0L, username = "", nickname = "",
                                avatar = "", gender = 0, birthday = "",
                                signature = "", followCount = 0L, followerCount = 0L,
                                videoCount = 0L, likeCount = 0L, isFollowed = false,
                                createdAt = "", updatedAt = ""
                            )
                        )
                        videoCacheManager.preloadVideo(videoModel)
                        Log.d(TAG, "预下载视频: ${video.videoId}")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "预下载视频失败: ${e.message}")
                }
            }
        }

        private fun loadVideo(holder: VideoViewHolder, videoId: Long, position: Int) {
            // 获取当前用户ID
            val prefs = holder.itemView.context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
            val token = prefs.getString("user_token", null)
            val userId = if (token != null) {
                try {
                    val extractedUserId = com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token)
                    Log.d(TAG, "loadVideo: token exists, extracted userId=$extractedUserId")
                    extractedUserId
                } catch (e: Exception) {
                    Log.e(TAG, "loadVideo: failed to parse token", e)
                    0L
                }
            } else {
                Log.d(TAG, "loadVideo: token is null, userId=0")
                0L
            }

            Log.d(TAG, "loadVideo: videoId=$videoId, userId=$userId, token=${if (token != null) "exists" else "null"}")

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val response = api.getVideoDetail(videoId, userId)
                    withContext(Dispatchers.Main) {
                        if (response.isSuccessful) {
                            response.body()?.data?.let { video ->
                                // 检查视频是否已下架 (status = 5)
                                if (video.status == 5) {
                                    // 视频已下架，通知处理
                                    return@withContext
                                }
                                videoCache[position] = video

                                // 检查 holder 是否仍然对应正确的 position
                                if (holder.bindingAdapterPosition != RecyclerView.NO_POSITION &&
                                    holder.bindingAdapterPosition == position) {

                                    // 只有当这个位置是当前页面时才播放
                                    val currentPage = videoViewPager.currentItem
                                    if (position == currentPage) {
                                        holder.bind(video, position)
                                        onVideoLoaded(video)
                                    }
                                    // 同时预加载到缓存
                                    preloadVideoToCache(video)
                                }
                            }
                        } else {
                            // 处理视频已下架的情况（后端返回404错误）
                            if (response.code() == 404) {
                                Log.d(TAG, "Video removed detected in preload (404), position=$position")
                                // 视频已下架，停止预加载
                                return@withContext
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading video: ${e.message}")
                }
            }
        }

        fun updateVideo(position: Int, video: VideoItem, notifyChange: Boolean = true) {
            videoCache[position] = video
            if (notifyChange) {
                notifyItemChanged(position)
            }
        }

        /**
         * 更新视频统计数据（点赞、评论、收藏、分享数）
         */
        fun updateVideoStats(position: Int, video: VideoItem) {
            val cachedVideo = videoCache[position] ?: return
            // 更新缓存中的视频数据
            val updatedVideo = cachedVideo.copy(
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                shareCount = video.shareCount,
                favoriteCount = video.favoriteCount,
                isLiked = video.isLiked,
                isCollected = video.isCollected
            )
            videoCache[position] = updatedVideo
            // 更新当前显示的视频UI
            if (position == videoViewPager.currentItem) {
                val recyclerView = videoViewPager.getChildAt(0) as? RecyclerView
                val holder = recyclerView?.findViewHolderForAdapterPosition(position) as? VideoViewHolder
                holder?.updateVideoStats(updatedVideo)
            }
        }

        /**
         * 更新当前显示的视频信息UI（不重新绑定播放器）
         */
        fun updateCurrentVideoInfo(video: VideoItem) {
            // 找到当前正在播放的位置
            val currentPosition = videoViewPager.currentItem
            videoCache[currentPosition] = video
            // 通过 RecyclerView 获取 ViewHolder
            val recyclerView = videoViewPager.getChildAt(0) as? RecyclerView
            val holder = recyclerView?.findViewHolderForAdapterPosition(currentPosition) as? VideoViewHolder
            holder?.updateVideoInfo(video)
        }

        fun togglePlayPause(position: Int) {
            playingPlayers[position]?.let { player ->
                if (player.isPlaying()) {
                    player.pause()
                } else {
                    player.play()
                }
            }
        }

        fun pause(position: Int) {
            playingPlayers[position]?.pause()
        }

        fun resume(position: Int) {
            val player = playingPlayers[position]
            player?.autoPlayEnabled = true
            player?.play()
        }
        
        /**
         * 更新所有可见页面的自动播放状态
         * 当前页面：绑定视频并播放
         * 其他页面：暂停并静音
         */
        fun updateAutoPlayStatus(currentPage: Int) {
            // 1. 先处理所有已经绑定过播放器的页面
            for ((position, player) in playingPlayers) {
                if (position != currentPage) {
                    // 暂停其他页面并静音
                    player.autoPlayEnabled = false
                    player.pause()
                    Log.d(TAG, "暂停已绑定的播放器: position=$position")
                }
            }
            
            // 2. 处理可能存在的 ViewPager 子 View（即使没有绑定播放器）
            // 遍历 ViewPager 的所有子 View，暂停那些非当前页面的视频
            try {
                val viewPager = videoViewPager
                for (i in 0 until viewPager.childCount) {
                    val child = viewPager.getChildAt(i)
                    if (child is RecyclerView) {
                        for (j in 0 until child.childCount) {
                            val holderView = child.getChildAt(j)
                            // 尝试找到 VideoViewHolder
                            val holder = child.findViewHolderForAdapterPosition(j)
                            if (holder is VideoViewHolder && j != currentPage) {
                                // 确保播放器被暂停
                                holder.videoPlayer.autoPlayEnabled = false
                                holder.videoPlayer.pause()
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "遍历子View失败: ${e.message}")
            }
            
            // 3. 播放当前页面视频
            // 尝试获取当前页面的视频数据并绑定播放
            val cachedVideo = videoCache[currentPage]
            if (cachedVideo != null) {
                // 查找当前页面的 ViewHolder
                val recyclerView = videoViewPager.getChildAt(0) as? RecyclerView
                val holder = recyclerView?.findViewHolderForAdapterPosition(currentPage) as? VideoViewHolder
                if (holder != null) {
                    holder.videoPlayer.autoPlayEnabled = true
                    // 重新绑定视频
                    bindVideoToHolder(holder, cachedVideo)
                    holder.videoPlayer.play()
                    Log.d(TAG, "播放当前页面视频: ${cachedVideo.videoId}")
                }
            }
        }
        
        /**
         * 将视频绑定到 ViewHolder（用于页面切换时）
         */
        private fun bindVideoToHolder(holder: VideoViewHolder, video: VideoItem) {
            // 设置视频播放器
            val videoModel = Video(
                videoId = video.videoId,
                userId = 0L,
                title = video.title ?: "",
                description = video.description ?: "",
                cover = video.cover ?: "",
                videoUrl = video.videoUrl ?: "",
                duration = video.duration,
                size = 0L,
                width = 0,
                height = 0,
                fps = 0,
                bitrate = 0L,
                format = "",
                tags = video.tags ?: emptyList(),
                privacy = video.privacy ?: 0,
                status = 2,
                viewCount = video.viewCount,
                likeCount = video.likeCount,
                commentCount = video.commentCount,
                shareCount = 0L,
                favoriteCount = 0L,
                isLiked = video.isLiked,
                isFavorited = video.isCollected,
                createdAt = video.createdAt,
                author = com.tiktok.android_app.model.User(
                    userId = video.userId ?: 0L,
                    username = video.username ?: "",
                    nickname = video.nickname ?: "",
                    avatar = video.avatar ?: "",
                    gender = video.gender ?: 0,
                    birthday = "",
                    signature = video.signature ?: "",
                    followCount = video.followCount ?: 0L,
                    followerCount = video.followerCount ?: 0L,
                    videoCount = video.videoCount ?: 0L,
                    likeCount = video.likeCount ?: 0L,
                    isFollowed = video.isFollowed ?: false,
                    createdAt = "", updatedAt = ""
                )
            )
            holder.videoPlayer.setVideo(videoModel)
            
            // 更新视频信息UI（用户头像、用户名、描述、点赞数等）
            holder.updateVideoInfo(video)
            
            // 设置加载状态监听
            holder.videoPlayer.onVideoPrepared = {
                holder.loadingIndicator.visibility = View.GONE
            }
            
            // 显示加载中状态
            holder.loadingIndicator.visibility = View.VISIBLE
            
            // 自动播放
            holder.videoPlayer.play()
        }

        fun getVideoAtPosition(position: Int): VideoItem? {
            return videoCache[position]
        }

        /**
         * 绑定视频并播放（用于页面切换时）
         */
        fun bindAndPlayVideo(position: Int, video: VideoItem) {
            // 先更新缓存
            videoCache[position] = video

            // 查找对应位置的 ViewHolder
            try {
                val recyclerView = videoViewPager.getChildAt(0) as? RecyclerView
                val holder = recyclerView?.findViewHolderForAdapterPosition(position) as? VideoViewHolder
                if (holder != null) {
                    // 暂停其他所有视频
                    for ((pos, player) in playingPlayers) {
                        if (pos != position) {
                            player.pause()
                            player.autoPlayEnabled = false
                        }
                    }
                    // 更新当前播放器的引用
                    playingPlayers[position] = holder.videoPlayer

                    // 绑定并播放当前视频
                    holder.bind(video, position)
                    onVideoLoaded(video)
                    Log.d(TAG, "bindAndPlayVideo: position=$position, videoId=${video.videoId}")
                } else {
                    // 如果 ViewHolder 不存在，标记当前位置需要在下一次绑定时播放
                    Log.d(TAG, "ViewHolder not found for position: $position")
                }
            } catch (e: Exception) {
                Log.e(TAG, "bindAndPlayVideo failed: ${e.message}")
            }
        }

        override fun getItemCount(): Int = videoIds.size

        inner class VideoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val videoPlayer: TikTokVideoPlayer = itemView.findViewById(R.id.videoPlayer)
            val loadingIndicator: ProgressBar = itemView.findViewById(R.id.loadingIndicator)

            // 右侧交互组件
            private val userAvatar: com.tiktok.android_app.widget.CircleImageView = itemView.findViewById(R.id.userAvatar)
            private val btnLike: ImageView = itemView.findViewById(R.id.btnLike)
            private val tvLikeCount: TextView = itemView.findViewById(R.id.tvLikeCount)
            private val likeContainer: View = itemView.findViewById(R.id.likeContainer)
            // 点赞动画视图（与首页一致）
            private val likeAnimationView: ImageView = itemView.findViewById(R.id.likeAnimationView)
            private val btnComment: ImageView = itemView.findViewById(R.id.btnComment)
            private val tvCommentCount: TextView = itemView.findViewById(R.id.tvCommentCount)
            private val commentContainer: View = itemView.findViewById(R.id.commentContainer)
            private val btnFavorite: ImageView = itemView.findViewById(R.id.btnFavorite)
            private val tvFavoriteCount: TextView = itemView.findViewById(R.id.tvFavoriteCount)
            private val favoriteContainer: View = itemView.findViewById(R.id.favoriteContainer)
            private val btnShare: ImageView = itemView.findViewById(R.id.btnShare)
            private val shareContainer: View = itemView.findViewById(R.id.shareContainer)
            private val btnMore: ImageView = itemView.findViewById(R.id.btnMore)
            private val moreContainer: View = itemView.findViewById(R.id.moreContainer)

            // 双击点赞效果（与首页一致）
            private val doubleTapLikeEffect: ImageView = itemView.findViewById(R.id.doubleTapLikeEffect)
            
            // 底部信息组件
            private val userName: TextView = itemView.findViewById(R.id.userName)
            private val videoDescription: TextView = itemView.findViewById(R.id.videoDescription)
            private val btnExpand: TextView = itemView.findViewById(R.id.btnExpand)
            
            // 进度条组件
            private val progressContainer: View = itemView.findViewById(R.id.progressContainer)
            private val videoProgressBar: SeekBar = itemView.findViewById(R.id.videoProgressBar)
            private val videoTimeDisplay: TextView = itemView.findViewById(R.id.videoTimeDisplay)
            
            // 当前视频数据
            private var currentVideo: VideoItem? = null
            private var isExpanded = false  // 是否已展开
            private var lastKnownDurationMs: Long = 0L  // 记录视频时长
            private var wasPlayingBeforeSeek = false  // 记录拖动进度条前的播放状态
            private val progressHandler = Handler(Looper.getMainLooper())
            private var progressRunnable: Runnable? = null

            // 旋转动画
            private var rotateAnimation: RotateAnimation? = null
            private var isMusicDiscRotating = false

            fun bind(video: VideoItem, position: Int = adapterPosition) {
                currentVideo = video
                Log.d(TAG, "Binding video: id=${video.videoId}, position=$position, title=${video.title}, videoUrl=${video.videoUrl}")

                // 启用自动播放
                videoPlayer.autoPlayEnabled = true

                // 暂停所有其他正在播放的视频，确保只有一个视频在播放
                for ((pos, player) in playingPlayers) {
                    if (pos != position) {
                        player.pause()
                        player.autoPlayEnabled = false
                    }
                }

                // 保存播放器引用
                playingPlayers[position] = videoPlayer

                // 设置视频播放器点击事件 - 暂停/播放
                videoPlayer.setOnClickListener {
                    if (videoPlayer.isPlaying()) {
                        videoPlayer.pause()
                        videoPlayer.showPauseIcon()
                    } else {
                        // 播放前先暂停其他所有视频
                        for ((playerPos, player) in playingPlayers) {
                            if (playerPos != position) {
                                player.pause()
                                player.autoPlayEnabled = false
                            }
                        }
                        videoPlayer.play()
                        videoPlayer.hidePlayOverlay()
                    }
                }

                // 设置视频数据
                val videoModel = Video(
                    videoId = video.videoId,
                    userId = 0L,
                    title = video.title ?: "",
                    description = video.description ?: "",
                    cover = video.cover ?: "",
                    videoUrl = video.videoUrl ?: "",
                    duration = video.duration,
                    size = 0L,
                    width = 0,
                    height = 0,
                    fps = 0,
                    bitrate = 0L,
                    format = "",
                    tags = video.tags ?: emptyList(),
                    privacy = video.privacy ?: 0,
                    status = 2,
                    viewCount = video.viewCount,
                    likeCount = video.likeCount,
                    commentCount = video.commentCount,
                    shareCount = 0L,
                    favoriteCount = 0L,
                    isLiked = video.isLiked,
                    isFavorited = video.isCollected,
                    createdAt = video.createdAt,
                    author = com.tiktok.android_app.model.User(
                        userId = 0L,
                        username = "",
                        nickname = "",
                        avatar = "",
                        gender = 0,
                        birthday = "",
                        signature = "",
                        followCount = 0L,
                        followerCount = 0L,
                        videoCount = 0L,
                        likeCount = 0L,
                        isFollowed = false,
                        createdAt = "",
                        updatedAt = ""
                    )
                )
                videoPlayer.setVideo(videoModel)

                // 设置加载状态监听
                videoPlayer.onVideoPrepared = {
                    loadingIndicator.visibility = View.GONE
                }

                videoPlayer.onVideoError = { error ->
                    loadingIndicator.visibility = View.GONE
                    Log.e(TAG, "Video error: ${error.message}")
                }

                // 显示加载中状态
                loadingIndicator.visibility = View.VISIBLE

                // 自动播放
                videoPlayer.play()
                
                // 设置视频信息UI
                setupVideoInfoUI(video)
                
                // 设置用户信息
                setupUserInfo(video)
                
                // 设置点击事件
                setupClickListeners()
                
                // 设置进度条
                setupProgressBar()
            }
            
            private fun setupVideoInfoUI(video: VideoItem) {
                // 更新点赞数
                tvLikeCount.text = NumberFormatter.formatCount(video.likeCount)

                // 更新评论数
                tvCommentCount.text = NumberFormatter.formatCount(video.commentCount)

                // 更新收藏数
                tvFavoriteCount.text = NumberFormatter.formatCount(video.favoriteCount)

                // 重置展开状态
                isExpanded = false

                // 更新视频描述和标签
                updateDescriptionWithTags(video.description, video.tags)

                // 更新点赞状态
                btnLike.setImageResource(if (video.isLiked) R.drawable.ic_like_filled else R.drawable.ic_like_outline)

                // 更新收藏状态 - 使用颜色变化（与首页一致）
                val favoriteColor = if (video.isCollected) {
                    ContextCompat.getColor(this@VideoPlayActivity, R.color.favorite_active)
                } else {
                    ContextCompat.getColor(this@VideoPlayActivity, R.color.favorite_default)
                }
                ImageViewCompat.setImageTintList(btnFavorite, android.content.res.ColorStateList.valueOf(favoriteColor))

                // 根据是否为自己的主页决定"更多"按钮的显示
                // 在自己的主页时显示"更多"按钮（用于管理自己的视频）
                // 在他人主页或观看历史时隐藏"更多"按钮，但保留点赞、评论、收藏功能
                moreContainer.visibility = if (isOwnProfile) View.VISIBLE else View.GONE

                // 根据是否为自己的主页控制点赞、收藏、分享按钮的可用性
                // 在自己的主页时禁用点赞、收藏、分享功能（但保留评论功能）
                // 在他人主页时启用点赞、收藏、分享功能
                val isActionEnabled = !isOwnProfile

                // 设置点赞按钮可用性
                btnLike.isEnabled = isActionEnabled
                btnLike.alpha = if (isActionEnabled) 1.0f else 0.5f
                tvLikeCount.alpha = if (isActionEnabled) 1.0f else 0.5f
                likeContainer.isEnabled = isActionEnabled

                // 设置收藏按钮可用性
                btnFavorite.isEnabled = isActionEnabled
                btnFavorite.alpha = if (isActionEnabled) 1.0f else 0.5f
                tvFavoriteCount.alpha = if (isActionEnabled) 1.0f else 0.5f
                favoriteContainer.isEnabled = isActionEnabled

                // 设置分享按钮可用性
                btnShare.isEnabled = isActionEnabled
                btnShare.alpha = if (isActionEnabled) 1.0f else 0.5f
                shareContainer.isEnabled = isActionEnabled

                // 评论按钮始终可用（不做限制）
                commentContainer.isEnabled = true
                btnComment.alpha = 1.0f
                tvCommentCount.alpha = 1.0f
            }

            /**
             * 更新视频信息UI（不重新绑定播放器）
             */
            fun updateVideoInfo(video: VideoItem) {
                currentVideo = video
                setupVideoInfoUI(video)
                setupUserInfo(video)
            }

            /**
             * 仅更新视频统计数据（点赞、评论、收藏数），不重新加载用户信息
             */
            fun updateVideoStats(video: VideoItem) {
                // 更新点赞数
                tvLikeCount.text = NumberFormatter.formatCount(video.likeCount)

                // 更新评论数
                tvCommentCount.text = NumberFormatter.formatCount(video.commentCount)

                // 更新收藏数
                tvFavoriteCount.text = NumberFormatter.formatCount(video.favoriteCount)

                // 更新点赞状态
                btnLike.setImageResource(if (video.isLiked) R.drawable.ic_like_filled else R.drawable.ic_like_outline)

                // 更新收藏状态
                btnFavorite.setImageResource(if (video.isCollected) R.drawable.ic_favorite_star else R.drawable.ic_favorite_star)
            }

/**
 * 更新视频描述和标签（标签为橙红色）
 */
private fun updateDescriptionWithTags(description: String?, tags: List<String>?) {
    val descriptionText = description ?: ""

    // tags 已经是 List<String> 类型
    val tagsList = tags ?: emptyList()
    val tagsText = tagsList.joinToString("") { "#$it" }
                
                val fullText = descriptionText + tagsText
                val spannable = android.text.SpannableString(fullText)
                
                // 如果有描述，设置描述文本颜色为白色
                if (descriptionText.isNotEmpty()) {
                    spannable.setSpan(
                        android.text.style.ForegroundColorSpan(android.graphics.Color.WHITE),
                        0,
                        descriptionText.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                
                // 如果有标签，设置标签颜色为橙红色
                if (tagsText.isNotEmpty()) {
                    val tagsStart = descriptionText.length
                    spannable.setSpan(
                        android.text.style.ForegroundColorSpan(0xFFFF6600.toInt()), // 橙红色
                        tagsStart,
                        fullText.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                
                videoDescription.text = spannable
                
                // 检查是否需要显示"更多"按钮
                videoDescription.post {
                    val lineCount = videoDescription.lineCount
                    if (lineCount > 2) {
                        // 需要截断显示
                        videoDescription.maxLines = 2
                        btnExpand.visibility = android.view.View.VISIBLE
                    } else {
                        btnExpand.visibility = android.view.View.GONE
                    }
                }
                
                // 设置"更多"按钮点击事件
                btnExpand.setOnClickListener {
                    isExpanded = !isExpanded
                    if (isExpanded) {
                        videoDescription.maxLines = Int.MAX_VALUE
                        btnExpand.text = "收起"
                    } else {
                        videoDescription.maxLines = 2
                        btnExpand.text = "...更多"
                    }
                }
            }
            
            private fun setupUserInfo(video: VideoItem) {
                // 优先使用嵌套的 author 对象信息，同时兼容扁平结构
                val authorNickname = video.author?.nickname ?: video.nickname ?: video.username
                val authorAvatar = video.author?.avatar ?: video.avatar

                if (authorNickname != null) {
                    // 使用视频作者信息
                    userName.text = "@$authorNickname"

                    if (!authorAvatar.isNullOrBlank()) {
                        Glide.with(itemView.context)
                            .load(authorAvatar)
                            .placeholder(R.drawable.ic_default_avatar)
                            .error(R.drawable.ic_default_avatar)
                            .circleCrop()
                            .into(userAvatar)
                    } else {
                        userAvatar.setImageResource(R.drawable.ic_default_avatar)
                    }
                } else {
                    // 没有作者信息时显示默认占位符
                    userName.text = "@用户"
                    userAvatar.setImageResource(R.drawable.ic_default_avatar)
                }
            }
            
            private fun setupClickListeners() {
                // 头像点击事件，跳转到用户主页
                userAvatar.setOnClickListener {
                    currentVideo?.let { video ->
                        // 优先使用嵌套的 author 对象，同时兼容扁平结构
                        val authorUserId = video.author?.userId ?: video.userId
                        val authorUsername = video.author?.username ?: video.username
                        val authorNickname = video.author?.nickname ?: video.nickname
                        val authorAvatar = video.author?.avatar ?: video.avatar

                        if (authorUserId != null && authorUserId > 0) {
                            val intent = Intent(itemView.context, UserProfileActivity::class.java).apply {
                                putExtra("userId", authorUserId)
                                putExtra("username", authorUsername ?: "")
                                putExtra("nickname", authorNickname ?: "")
                                putExtra("avatar", authorAvatar ?: "")
                            }
                            itemView.context.startActivity(intent)
                        }
                    }
                }
                
                // 点赞按钮点击
                btnLike.setOnClickListener {
                    currentVideo?.let { video ->
                        handleLikeClick(video, adapterPosition)
                    }
                }
                
                // 评论按钮点击
                btnComment.setOnClickListener {
                    currentVideo?.let { video ->
                        handleCommentClick(video)
                    }
                }
                
                // 收藏按钮点击
                btnFavorite.setOnClickListener {
                    currentVideo?.let { video ->
                        handleFavoriteClick(video, adapterPosition)
                    }
                }

                // 分享按钮点击
                btnShare.setOnClickListener {
                    currentVideo?.let { video ->
                        handleShareClick(video)
                    }
                }
                
                // 更多按钮点击
                btnMore.setOnClickListener {
                    currentVideo?.let { video ->
                        handleMoreClick(video)
                    }
                }

                // 用户名点击事件，跳转到用户主页
                userName.setOnClickListener {
                    currentVideo?.let { video ->
                        val authorUserId = video.author?.userId ?: video.userId
                        val authorUsername = video.author?.username ?: video.username
                        val authorNickname = video.author?.nickname ?: video.nickname
                        val authorAvatar = video.author?.avatar ?: video.avatar

                        if (authorUserId != null && authorUserId > 0) {
                            val intent = Intent(itemView.context, UserProfileActivity::class.java).apply {
                                putExtra("userId", authorUserId)
                                putExtra("username", authorUsername ?: "")
                                putExtra("nickname", authorNickname ?: "")
                                putExtra("avatar", authorAvatar ?: "")
                            }
                            itemView.context.startActivity(intent)
                        }
                    }
                }
            }
            
            /**
             * 设置进度条
             */
            private fun setupProgressBar() {
                // 显示进度条容器
                progressContainer.visibility = View.VISIBLE
                
                // 设置进度条拖动监听
                videoProgressBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (fromUser) {
                            // 用户拖动进度条，实时更新时间显示
                            val duration = videoPlayer.getDuration()
                            // 更新 last known duration when available
                            if (duration > 0L) lastKnownDurationMs = duration
                            val useDuration = if (duration > 0L) duration else lastKnownDurationMs
                            if (useDuration > 0L) {
                                val currentPosition = (useDuration * progress / 100).toLong()
                                updateVideoTimeDisplay(currentPosition, useDuration)
                            }
                        }
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) {
                        // 开始拖动时显示时间、隐藏视频交互元素并暂停视频
                        videoTimeDisplay.visibility = View.VISIBLE
                        // 记录拖动前的播放状态
                        wasPlayingBeforeSeek = videoPlayer.isPlaying()
                        videoPlayer.pause()
                    }

                    override fun onStopTrackingTouch(seekBar: SeekBar?) {
                        // 停止拖动时隐藏时间
                        videoTimeDisplay.visibility = View.GONE
                        // 执行跳转
                        val progress = seekBar?.progress ?: 0
                        videoPlayer.seekToProgress(progress)
                        // 恢复之前的播放状态
                        if (wasPlayingBeforeSeek) {
                            videoPlayer.play()
                        }
                    }
                })
                
                // 开始更新进度
                startProgressUpdate()
            }
            
            /**
             * 开始更新进度条
             */
            private fun startProgressUpdate() {
                progressRunnable?.let { progressHandler.removeCallbacks(it) }
                
                progressRunnable = object : Runnable {
                    override fun run() {
                        if (videoPlayer.isPlaying()) {
                            val duration = videoPlayer.getDuration()
                            if (duration > 0L) {
                                lastKnownDurationMs = duration
                                val currentPosition = videoPlayer.getCurrentPosition()
                                val progress = (currentPosition * 100 / duration).toInt()
                                videoProgressBar.progress = progress
                                updateVideoTimeDisplay(currentPosition, duration)
                            }
                        }
                        progressHandler.postDelayed(this, 100) // 100毫秒更新一次实现平滑滑动
                    }
                }
                progressHandler.post(progressRunnable!!)
            }
            
            /**
             * 停止更新进度条
             */
            fun stopProgressUpdate() {
                progressRunnable?.let { progressHandler.removeCallbacks(it) }
                progressRunnable = null
            }
            
            /**
             * 更新时间显示
             */
            private fun updateVideoTimeDisplay(currentPositionMs: Long, durationMs: Long) {
                val currentTime = formatTime(currentPositionMs)
                val totalTime = formatTime(durationMs)
                videoTimeDisplay.text = "$currentTime / $totalTime"
            }
            
            /**
             * 格式化时间
             */
            private fun formatTime(timeMs: Long): String {
                val totalSeconds = timeMs / 1000
                val minutes = totalSeconds / 60
                val seconds = totalSeconds % 60
                return String.format("%02d:%02d", minutes, seconds)
            }
            
            private fun handleLikeClick(video: VideoItem, position: Int) {
                // 检查登录状态
                val prefs = itemView.context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                val userId = prefs.getLong("user_id", 0)

                if (userId <= 0) {
                    Log.w(TAG, "User not logged in, cannot like video")
                    UnifiedToast.showCenter(itemView.context, "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return
                }

                // 如果是自己的主页，不允许点赞
                if (isOwnProfile) {
                    UnifiedToast.showCenter(itemView.context, "无法对自己视频点赞", ColorTheme.DARK_TRANSPARENT)
                    return
                }

                // 先本地更新数据
                val newLikeCount = if (video.isLiked) {
                    (video.likeCount - 1).coerceAtLeast(0)
                } else {
                    video.likeCount + 1
                }
                val newIsLiked = !video.isLiked

                // 立即更新本地UI
                tvLikeCount.text = NumberFormatter.formatCount(newLikeCount)
                btnLike.setImageResource(if (newIsLiked) R.drawable.ic_like_filled else R.drawable.ic_like_outline)

                // 播放点赞动画（与首页一致）
                if (newIsLiked) {
                    playLikeActivateAnimation()
                } else {
                    playLikeDeactivateAnimation()
                }

                // 更新缓存
                videoCache[position] = video.copy(
                    isLiked = newIsLiked,
                    likeCount = newLikeCount
                )

                // 使用行为上报接口（与首页一致）
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val behaviorRequest = com.tiktok.android_app.network.BehaviorRequest(
                            userId = userId,
                            videoId = video.videoId,
                            behaviorType = com.tiktok.android_app.network.BehaviorType.LIKE
                        )
                        val response = recommendApi.recordLikeBehavior(behaviorRequest)
                        withContext(Dispatchers.Main) {
                            if (response.isSuccessful) {
                                Log.d(TAG, "Like behavior reported successfully")
                                // 行为上报成功后，也更新服务器上的点赞状态
                                api.likeVideo(video.videoId, userId)
                            } else {
                                Log.w(TAG, "Like behavior report failed: ${response.code()}")
                                // 即使行为上报失败，也尝试更新服务器点赞状态
                                api.likeVideo(video.videoId, userId)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error reporting like behavior: ${e.message}")
                        // 发生异常时也尝试调用旧API作为后备
                        try {
                            api.likeVideo(video.videoId, userId)
                        } catch (e2: Exception) {
                            Log.e(TAG, "Fallback like API also failed: ${e2.message}")
                        }
                    }
                }
            }

            /**
             * 点赞激活动画（与首页一致）
             */
            private fun playLikeActivateAnimation() {
                likeAnimationView.apply {
                    animate().cancel()
                    visibility = View.VISIBLE
                    alpha = 0f
                    scaleX = 0.2f
                    scaleY = 0.2f
                    animate()
                        .alpha(1f)
                        .scaleX(1.1f)
                        .scaleY(1.1f)
                        .setDuration(180L)
                        .setInterpolator(OvershootInterpolator())
                        .withEndAction {
                            animate()
                                .alpha(0f)
                                .scaleX(0.85f)
                                .scaleY(0.85f)
                                .setDuration(150L)
                                .withEndAction {
                                    visibility = View.GONE
                                    scaleX = 0.5f
                                    scaleY = 0.5f
                                }
                                .start()
                        }
                        .start()
                }

                btnLike.animate().cancel()
                btnLike.scaleX = 0.8f
                btnLike.scaleY = 0.8f
                btnLike.animate()
                    .scaleX(1.15f)
                    .scaleY(1.15f)
                    .setDuration(150L)
                    .setInterpolator(OvershootInterpolator())
                    .withEndAction {
                        btnLike.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(100L)
                            .start()
                    }
                    .start()
            }

            /**
             * 取消点赞动画（与首页一致）
             */
            private fun playLikeDeactivateAnimation() {
                btnLike.animate().cancel()
                btnLike.scaleX = 1f
                btnLike.scaleY = 1f
                btnLike.animate()
                    .scaleX(0.9f)
                    .scaleY(0.9f)
                    .setDuration(100L)
                    .withEndAction {
                        btnLike.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(80L)
                            .start()
                    }
                    .start()
            }

            /**
             * 收藏激活动画（与首页一致）
             */
            private fun playFavoriteActivateAnimation() {
                btnFavorite.animate().cancel()
                btnFavorite.scaleX = 0.8f
                btnFavorite.scaleY = 0.8f
                btnFavorite.alpha = 0.9f
                btnFavorite.animate()
                    .scaleX(1.05f)
                    .scaleY(1.05f)
                    .alpha(1f)
                    .setDuration(200L)
                    .setInterpolator(OvershootInterpolator())
                    .withEndAction {
                        btnFavorite.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(140L)
                            .setInterpolator(OvershootInterpolator())
                            .start()
                    }
                    .start()
            }

            /**
             * 取消收藏动画（与首页一致）
             */
            private fun playFavoriteDeactivateAnimation() {
                btnFavorite.animate().cancel()
                btnFavorite.scaleX = 1f
                btnFavorite.scaleY = 1f
                btnFavorite.alpha = 0.9f
                btnFavorite.animate()
                    .scaleX(0.9f)
                    .scaleY(0.9f)
                    .alpha(0.9f)
                    .setDuration(100L)
                    .withEndAction {
                        btnFavorite.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(80L)
                            .start()
                    }
                    .start()
            }

            private fun handleCommentClick(video: VideoItem) {
                val videoModel = Video(
                    videoId = video.videoId,
                    userId = 0L,
                    title = video.title ?: "",
                    description = video.description ?: "",
                    cover = video.cover ?: "",
                    videoUrl = video.videoUrl ?: "",
                    duration = video.duration,
                    size = 0L,
                    width = 0,
                    height = 0,
                    fps = 0,
                    bitrate = 0L,
                    format = "",
                    tags = video.tags ?: emptyList(),
                    privacy = video.privacy ?: 0,
                    status = 2,
                    viewCount = video.viewCount,
                    likeCount = video.likeCount,
                    commentCount = video.commentCount,
                    shareCount = 0L,
                    favoriteCount = 0L,
                    isLiked = false,
                    isFavorited = false,
                    createdAt = video.createdAt,
                    author = com.tiktok.android_app.model.User(
                        userId = 0L,
                        username = "",
                        nickname = "",
                        avatar = "",
                        gender = 0,
                        birthday = "",
                        signature = "",
                        followCount = 0L,
                        followerCount = 0L,
                        videoCount = 0L,
                        likeCount = 0L,
                        isFollowed = false,
                        createdAt = "",
                        updatedAt = ""
                    )
                )
                
                val commentFragment = BottomSheetCommentFragment.newInstance(videoModel) { comment ->
                    Log.d(TAG, "Comment submitted: $comment")
                }
                commentFragment.setCommentSheetInteractionListener(object : BottomSheetCommentFragment.CommentSheetInteractionListener {
                    override fun onCommentCountUpdated(videoId: Long, commentCount: Long) {
                        // 更新当前视频的评论数
                        val position = bindingAdapterPosition
                        if (position != RecyclerView.NO_POSITION) {
                            videoCache[position] = video.copy(commentCount = commentCount)
                            // 更新当前绑定的视频的评论数显示
                            tvCommentCount.text = NumberFormatter.formatCount(commentCount)
                        }
                    }
                })
                commentFragment.show((itemView.context as AppCompatActivity).supportFragmentManager, "comment")
            }
            
            private fun handleFavoriteClick(video: VideoItem, position: Int) {
                // 检查登录状态
                val prefs = itemView.context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                val userId = prefs.getLong("user_id", 0)

                if (userId <= 0) {
                    Log.w(TAG, "User not logged in, cannot collect video")
                    UnifiedToast.showCenter(itemView.context, "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return
                }

                // 如果是自己的主页，不允许收藏
                if (isOwnProfile) {
                    UnifiedToast.showCenter(itemView.context, "无法对自己视频收藏", ColorTheme.DARK_TRANSPARENT)
                    return
                }

                // 先本地更新数据
                val newFavoriteCount = if (video.isCollected) {
                    (video.favoriteCount - 1).coerceAtLeast(0)
                } else {
                    video.favoriteCount + 1
                }
                val newIsCollected = !video.isCollected

                // 立即更新本地UI
                btnFavorite.setImageResource(if (newIsCollected) R.drawable.ic_favorite_star else R.drawable.ic_favorite_star)
                tvFavoriteCount.text = NumberFormatter.formatCount(newFavoriteCount)

                // 播放收藏动画（与首页一致）
                if (newIsCollected) {
                    playFavoriteActivateAnimation()
                } else {
                    playFavoriteDeactivateAnimation()
                }

                // 更新缓存
                videoCache[position] = video.copy(
                    isCollected = newIsCollected,
                    favoriteCount = newFavoriteCount
                )

                // 使用行为上报接口（与首页一致）
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val behaviorRequest = com.tiktok.android_app.network.BehaviorRequest(
                            userId = userId,
                            videoId = video.videoId,
                            behaviorType = com.tiktok.android_app.network.BehaviorType.COLLECT
                        )
                        val response = recommendApi.recordCollectBehavior(behaviorRequest)
                        withContext(Dispatchers.Main) {
                            if (response.isSuccessful) {
                                Log.d(TAG, "Collect behavior reported successfully")
                                // 行为上报成功后，也更新服务器上的收藏状态
                                api.collectVideo(video.videoId, userId)
                            } else {
                                Log.w(TAG, "Collect behavior report failed: ${response.code()}")
                                // 即使行为上报失败，也尝试更新服务器收藏状态
                                api.collectVideo(video.videoId, userId)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error reporting collect behavior: ${e.message}")
                        // 发生异常时也尝试调用旧API作为后备
                        try {
                            api.collectVideo(video.videoId, userId)
                        } catch (e2: Exception) {
                            Log.e(TAG, "Fallback collect API also failed: ${e2.message}")
                        }
                    }
                }
            }

            private fun handleShareClick(video: VideoItem) {
                // 检查登录状态
                val prefs = itemView.context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
                val userId = prefs.getLong("user_id", 0)

                if (userId <= 0) {
                    Log.w(TAG, "User not logged in, cannot share video")
                    UnifiedToast.showCenter(itemView.context, "请先登录", ColorTheme.DARK_TRANSPARENT)
                    return
                }

                // 如果是自己的主页，不允许分享
                if (isOwnProfile) {
                    UnifiedToast.showCenter(itemView.context, "无法对自己视频分享", ColorTheme.DARK_TRANSPARENT)
                    return
                }

                val shareFragment = ShareBottomSheetFragment.newInstance(video)
                shareFragment.setOnShareToFriendListener { v ->
                    // 显示好友列表弹窗
                    showShareFriendsBottomSheet(itemView.context, v)
                }
                shareFragment.setOnShareLinkListener { v, newShareCount ->
                    // 生成分享链接成功，通知适配器更新
                    Log.d(TAG, "Share link generated, count: $newShareCount")
                }
                shareFragment.setOnSharePlatformListener { v, newShareCount ->
                    // 分享到其他平台成功，通知适配器更新
                    Log.d(TAG, "Share to platform successful, count: $newShareCount")
                }
                shareFragment.show((itemView.context as AppCompatActivity).supportFragmentManager, "share")
            }

            private fun showShareFriendsBottomSheet(context: Context, video: com.tiktok.android_app.network.VideoItem) {
                val bottomSheetFragment = ShareFriendsBottomSheetFragment.newInstance(video)
                bottomSheetFragment.setOnShareSuccessListener { friend, shareCount ->
                    // 分享成功，记录日志
                    Log.d(TAG, "Shared to friend $friend, new count: $shareCount")
                }
                bottomSheetFragment.show((context as AppCompatActivity).supportFragmentManager)
            }
            
            private fun handleMoreClick(video: VideoItem) {
                val popupView = LayoutInflater.from(itemView.context).inflate(R.layout.popup_video_more_options, null)
                val popupWindow = PopupWindow(
                    popupView,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    true
                )
                
                popupWindow.setBackgroundDrawable(ContextCompat.getDrawable(itemView.context, R.drawable.bg_popup_menu))
                
                // 已下架的视频：只允许删除，其他选项禁用
                val isRemoved = video.status == 5

                if (isRemoved) {
                    // 更新视频状态 - 禁用
                    popupView.findViewById<View>(R.id.optionUpdateStatus)?.apply {
                        setOnClickListener { UnifiedToast.showCenter(itemView.context, "该视频已下架，无法操作", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) }
                        alpha = 0.4f
                        isEnabled = false
                    }
                    // 编辑视频信息 - 禁用
                    popupView.findViewById<View>(R.id.optionEditVideo)?.apply {
                        setOnClickListener { UnifiedToast.showCenter(itemView.context, "该视频已下架，无法操作", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) }
                        alpha = 0.4f
                        isEnabled = false
                    }
                    // 隐私设置 - 禁用
                    popupView.findViewById<View>(R.id.optionPrivacy)?.apply {
                        setOnClickListener { UnifiedToast.showCenter(itemView.context, "该视频已下架，无法操作", com.tiktok.android_app.utils.ColorTheme.DARK_TRANSPARENT) }
                        alpha = 0.4f
                        isEnabled = false
                    }
                    // 删除视频 - 保持可用
                    popupView.findViewById<View>(R.id.optionDelete)?.apply {
                        alpha = 1.0f
                        isEnabled = true
                    }
                    // 再次提交审核 - 隐藏（已下架的视频不在审核流程中）
                    popupView.findViewById<View>(R.id.optionResubmit)?.visibility = View.GONE
                } else {
                    popupView.findViewById<View>(R.id.optionUpdateStatus)?.setOnClickListener {
                        popupWindow.dismiss()
                        updateVideoStatus(video)
                    }
                    
                    popupView.findViewById<View>(R.id.optionEditVideo)?.setOnClickListener {
                        popupWindow.dismiss()
                        showEditVideoDialog(video)
                    }
                    
                    popupView.findViewById<View>(R.id.optionPrivacy)?.setOnClickListener {
                        popupWindow.dismiss()
                        showPrivacyDialog(video)
                    }
                    
                    popupView.findViewById<View>(R.id.optionDelete)?.setOnClickListener {
                        popupWindow.dismiss()
                        showDeleteConfirmDialog(video)
                    }
                    
                    // 再次提交审核 - 仅在被拒绝的视频显示
                    val optionResubmit = popupView.findViewById<View>(R.id.optionResubmit)
                    if (video.auditStatus == 3) { // 3-拒绝
                        optionResubmit?.visibility = View.VISIBLE
                        optionResubmit?.setOnClickListener {
                            popupWindow.dismiss()
                            resubmitForReview(video)
                        }
                    } else {
                        optionResubmit?.visibility = View.GONE
                    }
                }
                
                // 显示在按钮左侧 - 需要先测量popupView的尺寸
                val location = IntArray(2)
                btnMore.getLocationOnScreen(location)
                
                // 先测量popupView的尺寸
                val widthSpec = View.MeasureSpec.makeMeasureSpec((itemView.context.resources.displayMetrics.widthPixels * 0.6).toInt(), View.MeasureSpec.AT_MOST)
                val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                popupView.measure(widthSpec, heightSpec)
                
                val popupWidth = popupView.measuredWidth
                val popupHeight = popupView.measuredHeight
                
                // x坐标：按钮左边缘 - popup宽度
                val x = location[0] - popupWidth
                // y坐标：按钮垂直居中 - popup高度的一半，并确保不超出屏幕顶部
                val y = location[1] + btnMore.height / 2 - popupHeight / 2
                
                popupWindow.showAtLocation(btnMore, Gravity.NO_GRAVITY, x, y)
            }
        }
    }

    // 以下方法供Adapter调用

    private fun showEditVideoDialog(video: VideoItem) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_video_info, null)

        val titleInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.inputVideoTitle)
        val descInput = dialogView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.inputVideoDescription)

        titleInput.setText(video.title)
        descInput.setText(video.description)

        // 标题字数统计
        val titleCountText = dialogView.findViewById<TextView>(R.id.titleCountText)
        titleCountText?.text = "${video.title?.length ?: 0}/30"
        
        titleInput?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val length = s?.length ?: 0
                titleCountText?.text = "$length/30"
                // 接近上限时变为红色警告
                titleCountText?.setTextColor(
                    if (length >= 27) ContextCompat.getColor(this@VideoPlayActivity, R.color.red)
                    else ContextCompat.getColor(this@VideoPlayActivity, R.color.gray)
                )
            }
        })

        // 描述字数统计
        val descCountText = dialogView.findViewById<TextView>(R.id.descriptionCountText)
        descCountText?.text = "${video.description?.length ?: 0}/120"
        
        descInput?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val length = s?.length ?: 0
                descCountText?.text = "$length/120"
                // 接近上限时变为红色警告
                descCountText?.setTextColor(
                    if (length >= 108) ContextCompat.getColor(this@VideoPlayActivity, R.color.red)
                    else ContextCompat.getColor(this@VideoPlayActivity, R.color.gray)
                )
            }
        })

        // 使用自定义布局的对话框
        val dialog = AlertDialog.Builder(this, R.style.VideoEditDialog)
            .setView(dialogView)
            .create()

        // 查找并设置按钮点击事件
        dialogView.findViewById<MaterialButton>(R.id.btnSave)?.setOnClickListener {
            val newTitle = titleInput.text.toString()
            val newDesc = descInput.text.toString()
            updateVideoInfoToServer(video.videoId, newTitle, newDesc)
            dialog.dismiss()
        }

        dialogView.findViewById<MaterialButton>(R.id.btnCancel)?.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showPrivacyDialog(video: VideoItem) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_privacy_options, null)
        
        val checkPublic = dialogView.findViewById<ImageView>(R.id.checkPublic)
        val checkFriends = dialogView.findViewById<ImageView>(R.id.checkFriends)
        val checkPrivate = dialogView.findViewById<ImageView>(R.id.checkPrivate)
        val optionPublic = dialogView.findViewById<LinearLayout>(R.id.optionPublic)
        val optionFriends = dialogView.findViewById<LinearLayout>(R.id.optionFriends)
        val optionPrivate = dialogView.findViewById<LinearLayout>(R.id.optionPrivate)
        
        // 根据当前隐私设置显示勾选
        // privacy: 0-公开, 1-仅关注者, 2-私密
        val currentPrivacy = video.privacy ?: 0
        checkPublic?.visibility = if (currentPrivacy == 0) View.VISIBLE else View.GONE
        checkFriends?.visibility = if (currentPrivacy == 1) View.VISIBLE else View.GONE
        checkPrivate?.visibility = if (currentPrivacy == 2) View.VISIBLE else View.GONE

        // 创建自定义标题视图（居中显示）
        val titleView = LayoutInflater.from(this).inflate(R.layout.dialog_privacy_title, null)

        val dialog = AlertDialog.Builder(this, R.style.VideoPrivacyDialog)
            .setCustomTitle(titleView)
            .setView(dialogView)
            .create()
        
        optionPublic?.setOnClickListener {
            updateVideoPrivacy(video.videoId, 0)
            dialog.dismiss()
        }
        
        optionFriends?.setOnClickListener {
            updateVideoPrivacy(video.videoId, 1)
            dialog.dismiss()
        }
        
        optionPrivate?.setOnClickListener {
            updateVideoPrivacy(video.videoId, 2)
            dialog.dismiss()
        }
        
        dialog.show()
    }

    private fun showDeleteConfirmDialog(video: VideoItem) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_delete_confirm, null)
        
        val dialog = AlertDialog.Builder(this, R.style.DeleteConfirmDialog)
            .setView(dialogView)
            .create()
        
        dialogView.findViewById<View>(R.id.btnCancel)?.setOnClickListener {
            dialog.dismiss()
        }
        
        dialogView.findViewById<View>(R.id.btnDelete)?.setOnClickListener {
            dialog.dismiss()
            deleteVideo(video.videoId)
        }
        
        dialog.show()
    }

    private fun updateVideoInfoToServer(videoId: Long, title: String, description: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = api.updateVideoInfo(videoId, title, description)
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        UnifiedToast.showCenter(this@VideoPlayActivity, "保存成功", ColorTheme.DARK_TRANSPARENT)
                        // 更新当前视频并刷新UI（不触发播放器重新绑定）
                        val position = videoIds.indexOf(videoId)
                        if (position >= 0) {
                            val currentVideoItem = videoAdapter?.getVideoAtPosition(position)
                            currentVideoItem?.let { video ->
                                val updatedVideo = video.copy(title = title, description = description)
                                // 只更新数据，不触发UI重新绑定，避免影响视频播放
                                videoAdapter?.updateVideo(position, updatedVideo, false)
                                // 刷新UI信息
                                videoAdapter?.updateCurrentVideoInfo(updatedVideo)
                            }
                        }
                    } else {
                        UnifiedToast.showCenter(this@VideoPlayActivity, "保存失败", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error updating video info: ${e.message}")
                withContext(Dispatchers.Main) {
                    UnifiedToast.showCenter(this@VideoPlayActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun updateVideoPrivacy(videoId: Long, privacy: Int) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = api.updateVideoPrivacy(videoId, privacy)
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        val message = if (privacy == 0) "已设置为公开" else "已设置为私密"
                        UnifiedToast.showCenter(this@VideoPlayActivity, message, ColorTheme.DARK_TRANSPARENT)
                        // 更新当前视频的隐私设置并刷新UI
                        val position = videoIds.indexOf(videoId)
                        if (position >= 0) {
                            val currentVideoItem = videoAdapter?.getVideoAtPosition(position)
                            currentVideoItem?.let { video ->
                                val updatedVideo = video.copy(privacy = privacy)
                                // 只更新数据，不触发UI重新绑定，避免影响视频播放
                                videoAdapter?.updateVideo(position, updatedVideo, false)
                                // 刷新UI信息
                                videoAdapter?.updateCurrentVideoInfo(updatedVideo)
                            }
                        }
                    } else {
                        UnifiedToast.showCenter(this@VideoPlayActivity, "设置失败", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error updating privacy: ${e.message}")
                withContext(Dispatchers.Main) {
                    UnifiedToast.showCenter(this@VideoPlayActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 更新视频状态 - 获取视频最新信息（审核状态、播放数据等）
     */
    private fun updateVideoStatus(video: VideoItem) {
        // 获取当前用户ID
        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val token = prefs.getString("user_token", null)
        val userId = if (token != null) {
            try {
                com.tiktok.android_app.utils.JwtUtils.getUserIdFromToken(token)
            } catch (e: Exception) {
                0L
            }
        } else {
            0L
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = api.getVideoDetail(video.videoId, userId)
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        response.body()?.data?.let { updatedVideo ->
                            // 检查视频是否已下架 (status = 5)
                            if (updatedVideo.status == 5) {
                                handleRemovedVideo()
                                return@withContext
                            }

                            // 更新列表中的视频数据
                            val position = videoIds.indexOf(video.videoId)
                            if (position >= 0) {
                                // 只更新数据，不触发UI重新绑定，避免影响视频播放
                                videoAdapter?.updateVideo(position, updatedVideo, false)
                                // 刷新当前视频的UI信息（点赞数、评论数、收藏数、描述、标签等）
                                videoAdapter?.updateCurrentVideoInfo(updatedVideo)
                            }

                            // 显示审核状态
                            val auditStatus = updatedVideo.auditStatus
                            val statusText = when (auditStatus) {
                                0 -> "待审核"
                                1 -> "审核中"
                                2 -> "审核通过"
                                3 -> "审核拒绝"
                                else -> "未知"
                            }
                            UnifiedToast.showCenter(
                                this@VideoPlayActivity,
                                "视频状态已更新",
                                ColorTheme.DARK_TRANSPARENT
                            )
                        }
                    } else {
                        // 处理视频已下架的情况（后端返回404错误）
                        if (response.code() == 404) {
                            handleRemovedVideo()
                            return@withContext
                        }
                        UnifiedToast.showCenter(this@VideoPlayActivity, "获取视频状态失败", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error updating video status: ${e.message}")
                withContext(Dispatchers.Main) {
                    UnifiedToast.showCenter(this@VideoPlayActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    private fun deleteVideo(videoId: Long) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = api.deleteVideo(videoId)
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        // 删除本地缓存
                        videoCacheManager.clearVideoCache(videoId.toString())
                        
                        // 设置结果，通知上层刷新视频列表
                        val intent = Intent().putExtra(EXTRA_DELETED_VIDEO_ID, videoId)
                        setResult(RESULT_VIDEO_DELETED, intent)
                        
                        UnifiedToast.showCenter(this@VideoPlayActivity, "删除成功", ColorTheme.DARK_TRANSPARENT)
                        finish()
                    } else {
                        UnifiedToast.showCenter(this@VideoPlayActivity, "删除失败", ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error deleting video: ${e.message}")
                withContext(Dispatchers.Main) {
                    UnifiedToast.showCenter(this@VideoPlayActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }

    /**
     * 重新提交视频审核
     */
    private fun resubmitForReview(video: VideoItem) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = api.resubmitForReview(video.videoId)
                withContext(Dispatchers.Main) {
                    if (response.isSuccessful) {
                        // 更新当前视频的审核状态
                        val updatedVideo = response.body()?.data
                        if (updatedVideo != null) {
                            val position = videoIds.indexOf(video.videoId)
                            if (position >= 0) {
                                videoAdapter?.updateVideo(position, updatedVideo, false)
                            }
                        }
                        
                        // 设置结果，通知上层刷新
                        setResult(RESULT_VIDEO_UPDATED)
                        
                        UnifiedToast.showCenter(this@VideoPlayActivity, "已提交审核，请等待", ColorTheme.DARK_TRANSPARENT)
                    } else {
                        val message = response.body()?.message ?: "提交失败"
                        UnifiedToast.showCenter(this@VideoPlayActivity, message, ColorTheme.DARK_TRANSPARENT)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error resubmitting for review: ${e.message}")
                withContext(Dispatchers.Main) {
                    UnifiedToast.showCenter(this@VideoPlayActivity, "网络错误", ColorTheme.DARK_TRANSPARENT)
                }
            }
        }
    }
}
