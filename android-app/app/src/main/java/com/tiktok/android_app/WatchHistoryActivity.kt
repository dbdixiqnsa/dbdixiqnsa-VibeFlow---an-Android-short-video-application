package com.tiktok.android_app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tiktok.android_app.adapter.VideoGridAdapter
import com.tiktok.android_app.network.ApiClient
import com.tiktok.android_app.network.VideoApiService
import com.tiktok.android_app.network.VideoItem
import com.tiktok.android_app.network.WatchHistoryResponse
import com.tiktok.android_app.utils.ColorTheme
import com.tiktok.android_app.utils.UnifiedToast
import com.tiktok.android_app.VideoPlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 观看历史页面
 * 显示用户观看过的视频，以网格布局呈现
 */
class WatchHistoryActivity : AppCompatActivity() {

    private lateinit var rvWatchHistory: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyView: LinearLayout
    private lateinit var btnBack: View

    private lateinit var videoGridAdapter: VideoGridAdapter
    private var currentPage = 1
    private val pageSize = 15  // 每次加载15个视频（3列x5行）
    private var hasMoreData = true
    private var isLoading = false

    private lateinit var apiService: VideoApiService

    private var statsUpdateHandler: android.os.Handler? = null
    private var statsUpdateRunnable: Runnable? = null
    private val STATS_UPDATE_INTERVAL = 10000L // 10秒

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_watch_history)

        // 初始化API服务
        apiService = ApiClient.createService(VideoApiService::class.java)

        // 初始化视图
        initViews()

        // 设置RecyclerView
        setupRecyclerView()

        // 设置点击事件
        setupClickListeners()

        // 加载数据
        loadWatchHistory()

        // 初始化定时更新Handler
        statsUpdateHandler = android.os.Handler(android.os.Looper.getMainLooper())
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        rvWatchHistory = findViewById(R.id.rvWatchHistory)
        progressBar = findViewById(R.id.progressBar)
        emptyView = findViewById(R.id.emptyView)
    }

    private fun setupRecyclerView() {
        videoGridAdapter = VideoGridAdapter(mutableListOf()) { videoItem ->
            // 点击视频，跳转到播放页面
            // 传递视频ID数组和当前点击位置
            // 观看历史：传递 isOwnProfile=false，隐藏更多按钮但启用点赞评论收藏功能
            val videoIds = videoGridAdapter.getVideos().map { it.videoId }.toLongArray()
            val currentPosition = videoGridAdapter.getVideos().indexOfFirst { it.videoId == videoItem.videoId }
            val intent = VideoPlayActivity.newIntent(this, videoIds, currentPosition.coerceAtLeast(0), false)
            startActivity(intent)
        }

        rvWatchHistory.apply {
            layoutManager = GridLayoutManager(this@WatchHistoryActivity, 3)
            adapter = videoGridAdapter

            // 添加滚动监听，实现分页加载
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)

                    val layoutManager = recyclerView.layoutManager as GridLayoutManager
                    val totalItemCount = layoutManager.itemCount
                    val lastVisibleItem = layoutManager.findLastVisibleItemPosition()

                    // 滚动到底部时加载更多
                    if (lastVisibleItem >= totalItemCount - 6) {
                        loadMoreData()
                    }
                }
            })
        }
    }

    private fun setupClickListeners() {
        btnBack.setOnClickListener {
            finish()
        }
    }

    private fun loadWatchHistory() {
        if (isLoading) return

        isLoading = true
        progressBar.visibility = View.VISIBLE
        emptyView.visibility = View.GONE

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    apiService.getWatchHistory(currentPage, pageSize)
                }

                if (response.code == 200 && response.data != null) {
                    val historyData = response.data
                    val videos = historyData.videos.map { video ->
                        VideoItem(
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
                            userId = video.userId,
                            username = video.author?.username,
                            avatar = video.author?.avatar
                        )
                    }

                    if (videos.isEmpty() && currentPage == 1) {
                        emptyView.visibility = View.VISIBLE
                        rvWatchHistory.visibility = View.GONE
                    } else {
                        emptyView.visibility = View.GONE
                        rvWatchHistory.visibility = View.VISIBLE

                        if (currentPage == 1) {
                            videoGridAdapter.setVideos(videos)
                        } else {
                            videoGridAdapter.addVideos(videos)
                        }

                        hasMoreData = historyData.hasMore
                    }
                } else {
                    UnifiedToast.showCenter(
                        this@WatchHistoryActivity,
                        response.message ?: "获取观看历史失败",
                        ColorTheme.DARK_TRANSPARENT
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
                UnifiedToast.showCenter(
                    this@WatchHistoryActivity,
                    "加载失败: ${e.message}",
                    ColorTheme.DARK_TRANSPARENT
                )
            } finally {
                isLoading = false
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun loadMoreData() {
        if (isLoading || !hasMoreData) return
        currentPage++
        loadWatchHistory()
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
                val response = apiService.getWatchHistory(1, videoGridAdapter.itemCount)

                withContext(Dispatchers.Main) {
                    if (response.code == 200 && response.data != null) {
                        val updatedVideos = response.data.videos.map { video ->
                            VideoItem(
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
                                userId = video.userId,
                                username = video.author?.username,
                                avatar = video.author?.avatar
                            )
                        }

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
            } catch (e: Exception) {
                android.util.Log.e("WatchHistoryActivity", "Failed to refresh video likes", e)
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
